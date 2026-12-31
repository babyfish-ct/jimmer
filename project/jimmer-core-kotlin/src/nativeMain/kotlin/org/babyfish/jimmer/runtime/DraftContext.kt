package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.meta.PropId
import kotlin.reflect.KClass

actual open class DraftContext(
    private val parent: DraftContext? = null
) {
    private val objDraftEntries = mutableListOf<Pair<Any, Draft>>()
    private var disposers: MutableList<() -> Unit>? = null

    @Suppress("UNCHECKED_CAST")
    fun <D> toDraftObject(obj: Any?): D {
        if (obj == null || obj is Draft) return obj as D
        objDraftEntries.firstOrNull { it.first === obj }?.let { return it.second as D }
        val spi = obj as? ImmutableSpi
            ?: return obj as D
        val draft = spi.__type().draftFactory!!.invoke(this, obj)
        objDraftEntries += obj to draft
        return draft as D
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> unsafeCast(value: Any?): T = value as T

    fun <E : Any, D> toDraftList(
        owner: DraftSpi,
        propId: PropId,
        list: List<E>?,
        elementType: KClass<E>,
        isElementImmutable: Boolean
    ): List<D> {
        if (list == null) return unsafeCast(list)
        var draft = owner.__getListDraft(propId)
        if (draft == null || !draft.isBase(list)) {
            draft = ListDraft(this, elementType, list)
            owner.__setListDraft(propId, draft)
        }
        @Suppress("UNCHECKED_CAST")
        return draft as List<D>
    }

    fun <E> resolveList(owner: DraftSpi, propId: PropId, list: List<E>?): List<E> {
        if (list == null) return unsafeCast(list)
        val draft = owner.__getListDraft(propId)
        if (draft != null && draft.isBase(list)) {
            @Suppress("UNCHECKED_CAST")
            return draft.resolve() as List<E>
        }
        @Suppress("UNCHECKED_CAST")
        return resolveList(list) as List<E>
    }

    fun <E> resolveList(list: List<E>?): List<E>? =
        list?.map { resolveObject(it) }

    @Suppress("UNCHECKED_CAST")
    fun <E> resolveObject(obj: E): E {
        if (obj == null) return obj
        if (obj is List<*>) return resolveList(obj) as E
        val draft: Draft? = when (obj) {
            is Draft -> obj
            is ImmutableSpi -> objDraftEntries.firstOrNull { it.first === obj }?.second
            else -> null
        }
        if (draft == null) return obj
        val spi = draft as DraftSpi
        if (spi.__isResolved()) return spi.__resolve() as E
        return spi.__resolve() as E
    }

    fun addDisposer(disposer: (() -> Unit)?) {
        if (disposer != null) {
            (disposers ?: mutableListOf<() -> Unit>().also { disposers = it }).add(disposer)
        }
    }

    open fun dispose() {
        disposers?.forEach { it() }
        disposers = null
        objDraftEntries.clear()
    }
}
