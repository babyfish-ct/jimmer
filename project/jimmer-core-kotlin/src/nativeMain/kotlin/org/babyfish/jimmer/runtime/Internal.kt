package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableType

object Internal {
    private var currentContext: DraftContext? = null

    fun <E> prepareListForAssignment(ctx: DraftContext?, list: List<E>?): List<E>? {
        if (list == null) return null
        if (list is ListDraft<*>) {
            @Suppress("UNCHECKED_CAST")
            return if (ctx != null) list else list.resolve() as List<E>
        }
        return list
    }

    fun <T> requiresNewDraftContext(block: (DraftContext) -> T): T {
        val oldContext = currentContext
        val ctx = DraftContext(oldContext)
        currentContext = ctx
        try {
            return block(ctx)
        } finally {
            currentContext = oldContext
        }
    }

    fun produce(
        type: ImmutableType,
        base: Any?,
        resolveImmediately: Boolean,
        block: DraftConsumer<*>?
    ): Any? {
        val root = currentContext == null
        val ctx = currentContext ?: DraftContext(null).also { currentContext = it }
        try {
            val draft = createDraft(ctx, type, base)
            if (block != null) {
                @Suppress("UNCHECKED_CAST")
                (block as DraftConsumer<Any>).accept(draft)
            }
            return if (root || resolveImmediately) ctx.resolveObject<Any?>(draft) else draft
        } catch (e: Throwable) {
            throw e
        } finally {
            if (root) {
                ctx.dispose()
                currentContext = null
            }
        }
    }

    fun produce(
        type: ImmutableType,
        base: Any?,
        block: DraftConsumer<*>?
    ): Any? = produce(type, base, false, block)

    fun currentDraftContext(): DraftContext =
        currentContext ?: DraftContext(null).also { currentContext = it }

    fun createDraft(ctx: DraftContext?, type: ImmutableType, base: Any?): Draft {
        if (base is Draft) {
            val spi = base as DraftSpi
            if (spi.__draftContext() === ctx) return spi
            if (spi.__isResolved()) {
                return createDraft(ctx, type, spi.__resolve())
            }
            throw IllegalArgumentException("base cannot be draft of another draft context")
        }
        val factory = type.draftFactory
            ?: throw IllegalStateException("Type ${type.kotlinClass} has no draft factory")
        return factory.invoke(ctx, base)
    }

    fun <T> usingSqlDraftContext(block: SqlDraftContextFunction<T>): T {
        val oldCtx = currentContext
        val ctx = DraftContext(null)
        currentContext = ctx
        try {
            val result = block.execute(ctx)
            ctx.dispose()
            return result
        } finally {
            currentContext = oldCtx
        }
    }

    fun <T> usingSqlDraftContext(block: (DraftContext) -> T): T =
        usingSqlDraftContext(SqlDraftContextFunction { block(it) })

    fun produceList(
        type: ImmutableType,
        bases: Collection<*>,
        block: DraftConsumer<List<Draft>>?
    ): List<Any?> = produceList(type, bases, block, null)

    fun produceList(
        type: ImmutableType,
        bases: Collection<*>,
        block: DraftConsumer<List<Draft>>?,
        disposer: ((DraftContext) -> Unit)?
    ): List<Any?> {
        if (bases.isEmpty()) return emptyList()
        val root = currentContext == null
        val ctx = currentContext ?: DraftContext(null).also { currentContext = it }
        try {
            if (disposer != null) ctx.addDisposer { disposer(ctx) }
            val drafts = ArrayList<Any?>(bases.size)
            for (base in bases) {
                drafts.add(if (base != null) createDraft(ctx, type, base) else null)
            }
            if (block != null) {
                @Suppress("UNCHECKED_CAST")
                (block as DraftConsumer<Any>).accept(drafts)
            }
            val result = ArrayList<Any?>(drafts.size)
            for (value in drafts) {
                result.add(if (root) ctx.resolveObject(value) else value)
            }
            return result
        } finally {
            if (root) {
                ctx.dispose()
                currentContext = null
            }
        }
    }

    fun produceList(
        bases: Collection<*>,
        typeProvider: (Any) -> ImmutableType,
        block: DraftConsumer<List<Draft>>?,
        disposer: ((DraftContext) -> Unit)?
    ): List<Any?> {
        if (bases.isEmpty()) return emptyList()
        val root = currentContext == null
        val ctx = currentContext ?: DraftContext(null).also { currentContext = it }
        try {
            if (disposer != null) ctx.addDisposer { disposer(ctx) }
            val drafts = ArrayList<Any?>(bases.size)
            for (base in bases) {
                if (base != null) {
                    val type = typeProvider(base)
                    drafts.add(createDraft(ctx, type, base))
                } else {
                    drafts.add(null)
                }
            }
            if (block != null) {
                @Suppress("UNCHECKED_CAST")
                (block as DraftConsumer<Any>).accept(drafts)
            }
            val result = ArrayList<Any?>(drafts.size)
            for (value in drafts) {
                result.add(if (root) ctx.resolveObject(value) else value)
            }
            return result
        } finally {
            if (root) {
                ctx.dispose()
                currentContext = null
            }
        }
    }

    fun interface SqlDraftContextFunction<T> {
        fun execute(draftContext: DraftContext): T
    }
}
