package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.meta.ImmutableType
import java.sql.SQLException
import java.util.Arrays
import java.util.Collections
import java.util.function.BiFunction
import java.util.function.Consumer
import java.util.function.Function

object Internal {

    private val DRAFT_CONTEXT_LOCAL = ThreadLocal<DraftContext>()

    /**
     * Prepares a list value for storage in a generated draft or builder.
     * Live draft lists are retained when a context is present; builders without a context store resolved, unmodifiable lists.
     */
    @JvmStatic
    fun <E> prepareListForAssignment(
        ctx: DraftContext?,
        list: List<@JvmSuppressWildcards E>?
    ): List<E>? {
        var result = list
        if (result is ListDraft<*>) {
            if (ctx != null) {
                return result
            }
            result = (result as ListDraft<E>).resolve()
        }
        return ListUtils.unmodifiable(result)
    }

    @JvmStatic
    fun produce(
        type: ImmutableType,
        base: Any?,
        block: DraftConsumer<*>?
    ): Any? {
        return usingDraftContext { ctx, isRoot ->
            val draft: Any = createDraft(ctx, type, base)
            modifyDraft(draft, block)
            if (isRoot) ctx.resolveObject(draft) else draft
        }
    }

    @JvmStatic
    fun produce(
        type: ImmutableType,
        base: Any?,
        resolveImmediately: Boolean,
        block: DraftConsumer<*>?
    ): Any? {
        if (resolveImmediately) {
            return usingDraftContext { ctx, _ ->
                val draft: Any = createDraft(ctx, type, base)
                modifyDraft(draft, block)
                ctx.resolveObject(draft)
            }
        }
        return usingDraftContext { ctx, isRoot ->
            val draft: Any = createDraft(ctx, type, base)
            modifyDraft(draft, block)
            if (isRoot) ctx.resolveObject(draft) else draft
        }
    }

    @JvmStatic
    fun produce(
        type: ImmutableType,
        base: Any?,
        block: DraftConsumer<*>?,
        disposer: Consumer<DraftContext>?
    ): Any? {
        return usingDraftContext { ctx, isRoot ->
            ctx.addDisposer(disposer)
            val draft: Any = createDraft(ctx, type, base)
            modifyDraft(draft, block)
            if (isRoot) ctx.resolveObject(draft) else draft
        }
    }

    @JvmStatic
    fun produceList(
        type: ImmutableType,
        bases: Collection<*>,
        block: DraftConsumer<List<@JvmWildcard Draft>>?
    ): List<Any?> {
        return produceList(type, bases, block, null)
    }

    @JvmStatic
    fun produceList(
        type: ImmutableType,
        bases: Collection<*>,
        block: DraftConsumer<List<@JvmWildcard Draft>>?,
        disposer: Consumer<DraftContext>?
    ): List<Any?> {
        if (bases.isEmpty()) {
            return Collections.emptyList()
        }
        return usingDraftContext { ctx, isRoot ->
            ctx.addDisposer(disposer)
            val arr = arrayOfNulls<Any?>(bases.size)
            var index = 0
            for (base in bases) {
                if (base != null) {
                    arr[index] = createDraft(ctx, type, base)
                }
                index++
            }
            val detached = Arrays.asList(*arr)
            modifyDraft(detached, block)
            for (i in arr.indices) {
                arr[i] = detached[i]
            }
            if (isRoot) {
                for (i in arr.indices) {
                    arr[i] = ctx.resolveObject(arr[i])
                }
            }
            Collections.unmodifiableList(Arrays.asList(*arr))
        }
    }

    @JvmStatic
    fun produceList(
        bases: Collection<*>,
        typeProvider: Function<Any, ImmutableType>,
        block: DraftConsumer<List<@JvmWildcard Draft>>?,
        disposer: Consumer<DraftContext>?
    ): List<Any?> {
        if (bases.isEmpty()) {
            return Collections.emptyList()
        }
        return usingDraftContext { ctx, isRoot ->
            ctx.addDisposer(disposer)
            val arr = arrayOfNulls<Any?>(bases.size)
            var index = 0
            for (base in bases) {
                if (base != null) {
                    arr[index] = createDraft(ctx, typeProvider.apply(base), base)
                }
                index++
            }
            val detached = Arrays.asList(*arr)
            modifyDraft(detached, block)
            for (i in arr.indices) {
                arr[i] = detached[i]
            }
            if (isRoot) {
                for (i in arr.indices) {
                    arr[i] = ctx.resolveObject(arr[i])
                }
            }
            Collections.unmodifiableList(Arrays.asList(*arr))
        }
    }

    @JvmStatic
    fun currentDraftContext(): DraftContext {
        val ctx = DRAFT_CONTEXT_LOCAL.get()
        if (ctx == null) {
            throw IllegalStateException("No draft context")
        }
        return ctx
    }

    private fun <T> usingDraftContext(
        block: (DraftContext, Boolean) -> T
    ): T {
        var ctx = DRAFT_CONTEXT_LOCAL.get()
        if (ctx != null) {
            return block(ctx, false)
        }
        ctx = DraftContext(null)
        DRAFT_CONTEXT_LOCAL.set(ctx)
        try {
            val result = block(ctx, true)
            ctx.dispose()
            return result
        } finally {
            DRAFT_CONTEXT_LOCAL.remove()
        }
    }

    @JvmStatic
    @Throws(SQLException::class)
    fun <T> usingSqlDraftContext(
        block: SqlDraftContextFunction<T>
    ): T {
        val oldCtx = DRAFT_CONTEXT_LOCAL.get()
        val ctx = DraftContext(null)
        DRAFT_CONTEXT_LOCAL.set(ctx)
        try {
            val result = block.execute(ctx)
            ctx.dispose()
            return result
        } finally {
            if (oldCtx != null) {
                DRAFT_CONTEXT_LOCAL.set(oldCtx)
            } else {
                DRAFT_CONTEXT_LOCAL.remove()
            }
        }
    }

    @JvmStatic
    fun <T> requiresNewDraftContext(
        block: Function<DraftContext, T>
    ): T {
        val oldCtx = DRAFT_CONTEXT_LOCAL.get()
        val ctx = DraftContext(oldCtx)
        DRAFT_CONTEXT_LOCAL.set(ctx)
        try {
            return block.apply(ctx)
        } finally {
            if (oldCtx != null) {
                DRAFT_CONTEXT_LOCAL.set(oldCtx)
            } else {
                DRAFT_CONTEXT_LOCAL.remove()
            }
        }
    }

    @JvmStatic
    fun createDraft(
        ctx: DraftContext?,
        type: ImmutableType,
        base: Any?
    ): Draft {
        if (base is Draft) {
            val spi = base as DraftSpi
            if (spi.__draftContext() == ctx) {
                return spi
            }
            if (spi.__isResolved()) {
                return applyDraftFactory(type, ctx, spi.__resolve())
            }
            throw IllegalArgumentException("base cannot be draft of another draft context")
        }
        return applyDraftFactory(type, ctx, base)
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyDraftFactory(
        type: ImmutableType,
        ctx: DraftContext?,
        base: Any?
    ): Draft =
        (type.draftFactory as BiFunction<DraftContext?, Any?, Draft>).apply(ctx, base)

    @Suppress("UNCHECKED_CAST")
    private fun modifyDraft(
        draft: Any,
        block: DraftConsumer<*>?
    ) {
        if (block != null) {
            try {
                (block as DraftConsumer<Any>).accept(draft)
            } catch (ex: Throwable) {
                throw DraftConsumerUncheckedException.rethrow(ex)
            }
        }
    }

    fun interface SqlDraftContextFunction<T> {

        @Throws(SQLException::class)
        fun execute(draftContext: DraftContext): T
    }
}
