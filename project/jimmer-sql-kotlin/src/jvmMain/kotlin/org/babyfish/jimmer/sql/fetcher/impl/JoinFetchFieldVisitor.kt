package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.filter.CacheableFilter
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.Filters
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.Collections

abstract class JoinFetchFieldVisitor protected constructor(
    private val sqlClient: JSqlClientImplementor
) {

    private val maxJoinFetchDepth: Int = sqlClient.maxJoinFetchDepth

    fun visit(fetcher: Fetcher<*>) {
        visit0(fetcher, 0)
    }

    private fun visit0(fetcher: Fetcher<*>, depth: Int) {
        if (depth >= maxJoinFetchDepth) {
            for (field in fetcher.fieldMap.values) {
                visit(field, depth)
            }
        } else {
            for (field in fetcher.fieldMap.values) {
                if (isJoinField(field, sqlClient)) {
                    val enterValue = enter(field)
                    visit0(field.childFetcher!!, depth + 1)
                    leave(field, enterValue)
                } else {
                    visit(field, depth)
                }
            }
        }
        for (e in typeBranchFetcherMap(fetcher)) {
            if (!shouldVisitTypeBranch(e.key, e.value)) {
                continue
            }
            val enterValue = enterTypeBranch(e.key)
            visit0(e.value, depth)
            leaveTypeBranch(e.key, enterValue)
        }
    }

    protected abstract fun enter(field: Field): Any?

    protected abstract fun leave(field: Field, enterValue: Any?)

    protected open fun enterTypeBranch(branchType: ImmutableType): Any? = null

    protected open fun shouldVisitTypeBranch(branchType: ImmutableType, fetcher: Fetcher<*>): Boolean = true

    protected open fun leaveTypeBranch(branchType: ImmutableType, enterValue: Any?) {}

    protected open fun visit(field: Field, depth: Int) {}

    companion object {

        private fun typeBranchFetcherMap(fetcher: Fetcher<*>): Map<ImmutableType, Fetcher<*>> =
            if (fetcher is FetcherImplementor<*>) {
                fetcher.__getTypeBranchFetcherMap()
            } else {
                Collections.emptyMap()
            }

        @JvmStatic
        fun isJoinField(field: Field, sqlClient: JSqlClientImplementor): Boolean {
            var fetchType = field.fetchType
            if (fetchType == ReferenceFetchType.AUTO) {
                fetchType = sqlClient.defaultReferenceFetchType
            }
            if (fetchType == ReferenceFetchType.SELECT) {
                return false
            }
            val prop = field.prop
            if (!prop.isAssociation(TargetLevel.PERSISTENT) || prop.isReferenceList(TargetLevel.PERSISTENT)) {
                return false
            }
            val caches: Caches = sqlClient.caches
            val filters: Filters = sqlClient.filters
            val childFetcher = field.childFetcher
            if (childFetcher == null) {
                return false
            }
            if (isIdOnlyFetcher(childFetcher)) {
                if (filters.getTargetFilter(prop) == null) {
                    return false
                }
            }
            if (fetchType == ReferenceFetchType.JOIN_ALWAYS) {
                return true
            }
            var propCache: Cache<*, *>? = caches.getPropertyCache<Any, Any>(prop)
            if (propCache != null) {
                val filter: Filter<*>? = filters.getTargetFilter(prop)
                if (filter != null && (
                        filter !is CacheableFilter<*> ||
                            propCache !is Cache.Parameterized<*, *>
                        )
                ) {
                    propCache = null
                }
            }
            return propCache == null || caches.getObjectCache<Any, Any>(prop.targetType!!) == null
        }

        private fun isIdOnlyFetcher(fetcher: Fetcher<*>): Boolean =
            fetcher.fieldMap.size == 1 &&
                typeBranchFetcherMap(fetcher).isEmpty()

        @JvmStatic
        fun hasTableFields(
            fetcher: Fetcher<*>,
            sqlClient: JSqlClientImplementor,
            ignoreIdAndDiscriminator: Boolean
        ): Boolean {
            for (field in fetcher.fieldMap.values) {
                val prop = field.prop
                if (ignoreIdAndDiscriminator && (prop.isId || prop.isDiscriminator)) {
                    continue
                }
                if (prop.isColumnDefinition ||
                    prop.sqlTemplate is FormulaTemplate ||
                    isJoinField(field, sqlClient)
                ) {
                    return true
                }
            }
            for (typeBranchFetcher in typeBranchFetcherMap(fetcher).values) {
                if (hasTableFields(typeBranchFetcher, sqlClient, true)) {
                    return true
                }
            }
            return false
        }
    }
}
