package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.CircularReferenceException
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.sql.collection.AbstractIdViewList
import java.util.IdentityHashMap
import java.util.function.Consumer

actual open class DraftContext(
    private val parent: DraftContext?
) {

    private var objDraftMap: IdentityHashMap<Any, Draft>? = null

    private var disposerHolder: DisposerHolder? = null

    @Suppress("UNCHECKED_CAST")
    private fun <T> unsafeCast(value: Any?): T = value as T

    open fun <D> toDraftObject(obj: Any?): D {
        if (obj == null || obj is Draft) {
            return obj as D
        }
        var map = objDraftMap
        var draft = map?.get(obj)
        if (draft == null) {
            if (obj is List<*>) {
                throw IllegalArgumentException("DraftContext.toDraftObject dose not accept list")
            }
            val newDraft: Draft =
                (obj as ImmutableSpi).__type().draftFactory.apply(this, obj)
            if (map == null) {
                map = IdentityHashMap(1)
                objDraftMap = map
            }
            map[obj] = newDraft
            draft = newDraft
        }
        return draft as D
    }

    open fun <E, D> toDraftList(
        owner: DraftSpi,
        propId: PropId,
        list: List<@JvmSuppressWildcards E>?,
        elementType: Class<E>,
        isElementImmutable: Boolean
    ): List<D> {
        if (list == null || list is AbstractIdViewList<*, *>) {
            return unsafeCast(list)
        }
        var draft = owner.__getListDraft(propId)
        if (draft == null || !draft.isBase(list)) {
            val newDraft: ListDraft<*> =
                if (isElementImmutable) ListDraft(this, elementType, list)
                else ListDraft(elementType, list)
            draft = newDraft
            owner.__setListDraft(propId, newDraft)
        }
        return draft as List<D>
    }

    open fun <E> resolveList(
        owner: DraftSpi,
        propId: PropId,
        list: List<@JvmSuppressWildcards E>?
    ): List<E> {
        if (list == null) {
            return unsafeCast(null)
        }
        val draft = owner.__getListDraft(propId)
        if (draft != null && draft.isBase(list)) {
            return ListUtils.unmodifiable(draft.resolve() as List<E>)!!
        }
        return ListUtils.unmodifiable(resolveList(list))!!
    }

    open fun <E> resolveObject(obj: E): E {
        if (obj == null) {
            return obj
        }
        if (obj is List<*>) {
            throw IllegalArgumentException("DraftContext.resolveObject dose not accept list")
        }
        val draft: Draft? = when {
            obj is Draft -> obj
            obj is ImmutableSpi -> {
                val objDraftMap = this.objDraftMap
                objDraftMap?.get(obj)
            }
            else -> null
        }
        if (draft == null) {
            return obj
        }
        val spi = draft as DraftSpi
        if (spi.__isResolved()) {
            // Issue #597
            return spi.__resolve() as E
        }
        validateOtherDraft(
            spi.__draftContext(),
            "Cannot resolve the draft object because it belong to another draft context"
        )
        return spi.__resolve() as E
    }

    open fun <E> resolveList(list: List<@JvmSuppressWildcards E>?): List<E> {
        if (list == null) {
            return unsafeCast(null)
        }
        val draft: ListDraft<*>? =
            if (list is Draft) list as ListDraft<*> else null
        if (draft == null) {
            var newList: MutableList<E>? = null
            var index = 0
            for (e in list) {
                val resolved = resolveObject(e)
                if (resolved !== e) {
                    if (newList == null) {
                        newList = ArrayList(list.subList(0, index))
                    }
                }
                if (newList != null) {
                    newList.add(resolved)
                }
                index++
            }
            return newList ?: list
        }
        validateOtherDraft(
            draft.draftContext(),
            "Cannot resolve the draft list because it belong to another draft context"
        )
        return draft.resolve() as List<E>
    }

    private fun validateOtherDraft(ctx: DraftContext?, errorMessage: String) {
        if (ctx != null && ctx !== this) {
            var parent = this.parent
            while (parent != null) {
                if (parent === ctx) {
                    throw CircularReferenceException()
                }
                parent = parent.parent
            }
            throw IllegalArgumentException(errorMessage)
        }
    }

    open fun addDisposer(disposer: Consumer<DraftContext>?) {
        if (disposer != null) {
            disposerHolder = DisposerHolder(disposerHolder, disposer)
        }
    }

    open fun dispose() {
        val holder = disposerHolder
        if (holder != null) {
            holder.dispose(this)
            disposerHolder = null
        }
    }

    private class DisposerHolder(
        private val parent: DisposerHolder?,
        private val disposer: Consumer<DraftContext>
    ) {

        fun dispose(ctx: DraftContext) {
            disposer.accept(ctx)
            parent?.dispose(ctx)
        }
    }
}
