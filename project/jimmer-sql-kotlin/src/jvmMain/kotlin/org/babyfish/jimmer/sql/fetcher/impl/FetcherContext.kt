package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.LinkedHashMap
import java.util.Objects
import java.util.function.BiConsumer
import java.util.function.Supplier

internal class FetcherContext private constructor(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?
) {

    private val cache = FetchingCache()

    private val taskMap = LinkedHashMap<FetchedField, FetcherTask>()

    fun addAll(path: FetchPath?, fetcher: Fetcher<*>, drafts: Collection<DraftSpi?>) {
        for (draft in drafts) {
            if (draft != null) {
                TaskAdder(path, draft).visit(fetcher)
            }
        }
    }

    private inner class TaskAdder(
        private val path: FetchPath?,
        draft: DraftSpi
    ) : JoinFetchFieldVisitor(sqlClient) {

        private var draft: DraftSpi? = draft

        override fun enter(field: Field): Any? {
            val oldDraft = draft
            if (oldDraft != null) {
                this.draft = oldDraft.__get(field.prop.id) as DraftSpi?
            }
            return oldDraft
        }

        override fun leave(field: Field, enterValue: Any?) {
            this.draft = enterValue as DraftSpi?
        }

        override fun enterTypeBranch(branchType: ImmutableType): Any? {
            val oldDraft = draft
            if (oldDraft != null && !branchType.isAssignableFrom(oldDraft.__type())) {
                draft = null
            }
            return oldDraft
        }

        override fun leaveTypeBranch(branchType: ImmutableType, enterValue: Any?) {
            draft = enterValue as DraftSpi?
        }

        @Suppress("UNCHECKED_CAST")
        override fun visit(field: Field, depth: Int) {
            val currentDraft = draft ?: return
            if (!isFetchRequired(field)) {
                return
            }
            val recursionStrategy = field.recursionStrategy
            if (recursionStrategy != null &&
                !(recursionStrategy as RecursionStrategy<Any?>).isRecursive(
                    RecursionStrategy.Args<Any?>(currentDraft, 0)
                )
            ) {
                return
            }
            val task = taskMap.computeIfAbsent(FetchedField(path, field)) {
                FetcherTask(
                    cache,
                    sqlClient,
                    con,
                    path,
                    field
                )
            }
            task.add(currentDraft)
        }

        private fun isFetchRequired(field: Field): Boolean {
            val prop = field.prop
            if (prop.dependencies.isNotEmpty()) {
                return false
            }
            if (!prop.hasTransientResolver() && !prop.isAssociation(TargetLevel.ENTITY)) {
                return false
            }
            return !field.isSimpleField || (
                !field.isRawId &&
                    sqlClient.filters.getFilter(prop.targetType!!) != null
                )
        }
    }

    fun execute() {
        while (taskMap.isNotEmpty()) {
            val itr = taskMap.entries.iterator()
            val e = itr.next()
            if (e.value.execute()) {
                taskMap.remove(e.key)
            }
        }
    }

    private class FetchedField(val path: FetchPath?, val field: Field) {

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as FetchedField
            if (path != other.path) return false
            return field.prop == other.field.prop
        }

        override fun hashCode(): Int {
            var result = if (path != null) path.hashCode() else 0
            result = 31 * result + field.prop.hashCode()
            return result
        }

        override fun toString(): String =
            "Key{path='$path', field=$field}"
    }

    companion object {

        private val FETCHER_CONTEXT_LOCAL = ThreadLocal<FetcherContext>()

        @JvmStatic
        fun using(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            block: BiConsumer<FetcherContext, Boolean>
        ) {
            val existing = FETCHER_CONTEXT_LOCAL.get()
            if (existing != null) {
                block.accept(existing, false)
            } else {
                val ctx = FetcherContext(sqlClient, con)
                FETCHER_CONTEXT_LOCAL.set(ctx)
                try {
                    block.accept(ctx, true)
                } finally {
                    FETCHER_CONTEXT_LOCAL.remove()
                }
            }
        }

        @JvmStatic
        fun <T> withoutContext(supplier: Supplier<T>): T {
            val ctx = FETCHER_CONTEXT_LOCAL.get()
            if (ctx == null) {
                return supplier.get()
            }
            FETCHER_CONTEXT_LOCAL.remove()
            return try {
                supplier.get()
            } finally {
                FETCHER_CONTEXT_LOCAL.set(ctx)
            }
        }
    }
}
