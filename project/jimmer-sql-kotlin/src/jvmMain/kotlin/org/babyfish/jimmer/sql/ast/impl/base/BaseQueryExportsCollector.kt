package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.QueryAnalysisContext
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery
import java.util.ArrayList
import java.util.IdentityHashMap

class BaseQueryExportsCollector(
    private val ctx: QueryAnalysisContext
) {

    private var state: State? = null

    fun registerStatement(statement: AbstractMutableStatementImpl) {
        val tableLikeImplementor = statement.tableLikeImplementor ?: return
        if (!TableUtils.hasBaseTable(tableLikeImplementor)) {
            return
        }
        val scope = scope(statement)
        register(tableLikeImplementor, scope)
    }

    fun exportSelection(baseTableOwner: BaseTableOwner): BaseQueryExportCollectorSelection? {
        var owner = baseTableOwner
        val recursive = owner.baseTable.recursive
        if (recursive != null) {
            owner = BaseTableOwner(recursive, owner.index)
        }
        val baseTable = owner.baseTable
        val scope = scope(baseTable) ?: return null
        register(baseTable, scope)
        val mergedBy = MergedBaseQueryImpl.from(baseTable.query)
        if (mergedBy != null) {
            val cte = baseTable.isCte
            for (itemQuery in mergedBy.expandedQueries) {
                val itemBaseTable = mergedBy.itemBaseTable(itemQuery, cte)
                register(itemBaseTable, scope)
                state().scopeMapByQuery[itemQuery] = scope
                scope.requireExportSelection(BaseTableOwner(itemBaseTable, owner.index))
            }
        }
        return scope.requireExportSelection(owner)
    }

    fun toExports(
        canonicalBaseTableMap: Map<BaseTableSymbol, BaseTableSymbol>
    ): BaseQueryExports {
        val state = this.state ?: return BaseQueryExports.EMPTY
        synchronizeMergedExports(state)
        val resolverMap = IdentityHashMap<BaseQueryScope, BaseQueryExportResolver>()
        for (scope in state.scopeMap.values) {
            scope.prepareExports()
            resolverMap[scope] = BaseQueryExportResolver()
        }
        val baseTableMapByQuery = IdentityHashMap<ConfigurableBaseQuery<*>, BaseTableSymbol>()
        val resolverMapByBaseTable = IdentityHashMap<BaseTableSymbol, BaseQueryExportResolver>()
        for ((baseTable, scope) in state.scopeMapByBaseTable) {
            val resolver = resolverMap[scope]!!
            resolverMapByBaseTable[baseTable] = resolver
            val export = scope.exportOrNull(baseTable)
            if (export != null) {
                resolver.put(baseTable, export)
            }
            baseTableMapByQuery[baseTable.query] = baseTable
        }
        val renderMapByQuery = IdentityHashMap<ConfigurableBaseQuery<*>, BaseSelectionAliasRender>()
        for ((query, scope) in state.scopeMapByQuery) {
            val baseTable = baseTableMapByQuery[query]
            if (baseTable != null) {
                renderMapByQuery[query] = resolverMap[scope]!!.baseSelectionRender(
                    baseTable,
                    canonicalBaseTableMap
                )
            }
        }
        return BaseQueryExports(
            renderMapByQuery,
            resolverMapByBaseTable,
            canonicalBaseTableMap
        )
    }

    private fun register(tableLikeImplementor: TableLikeImplementor<*>, scope: BaseQueryScope) {
        if (tableLikeImplementor is BaseTableImplementor) {
            register(tableLikeImplementor.toSymbol(), scope)
        }
        if (tableLikeImplementor.hasBaseTable() && tableLikeImplementor is Iterable<*>) {
            for (child in tableLikeImplementor) {
                if (child !is TableLikeImplementor<*>) {
                    continue
                }
                register(child, scope)
            }
        }
    }

    private fun register(baseTable: BaseTableSymbol, scope: BaseQueryScope) {
        val state = state()
        state.scopeMapByBaseTable[baseTable] = scope
        state.scopeMapByQuery[baseTable.query] = scope
        val mergedBy = MergedBaseQueryImpl.from(baseTable.query)
        if (mergedBy != null) {
            val cte = baseTable.isCte
            for (itemQuery in mergedBy.expandedQueries) {
                val itemBaseTable = mergedBy.itemBaseTable(itemQuery, cte)
                state.scopeMapByBaseTable[itemBaseTable] = scope
                state.scopeMapByQuery[itemQuery] = scope
            }
        }
    }

    private fun scope(statement: AbstractMutableStatementImpl): BaseQueryScope =
        state().scopeMap.getOrPut(statement) { BaseQueryScope(ctx) }

    private fun scope(baseTableOwner: BaseTableOwner): BaseQueryScope? {
        var owner = baseTableOwner
        val recursive = owner.baseTable.recursive
        if (recursive != null) {
            owner = BaseTableOwner(recursive, owner.index)
        }
        return scope(owner.baseTable)
    }

    private fun scope(baseTable: BaseTableSymbol): BaseQueryScope? {
        val state = this.state
        var scope = state?.scopeMapByBaseTable?.get(baseTable)
        if (scope != null) {
            return scope
        }
        val statement = ctx.statement
        if (ctx.resolveBaseTable(baseTable) != null && statement != null) {
            scope = scope(statement)
            register(baseTable, scope)
            return scope
        }
        var parent = baseTable.parent
        while (parent != null) {
            if (parent is BaseTableSymbol) {
                scope = state?.scopeMapByBaseTable?.get(parent)
                if (scope != null) {
                    return scope
                }
            }
            parent = TableUtils.parent(parent)
        }
        return null
    }

    private fun synchronizeMergedExports(state: State) {
        val synchronizedMap = IdentityHashMap<BaseTableSymbol, Boolean>()
        for ((baseTable, scope) in state.scopeMapByBaseTable) {
            val mergedBy = MergedBaseQueryImpl.from(baseTable.query)
            if (mergedBy == null || synchronizedMap.containsKey(baseTable)) {
                continue
            }
            val baseTables = mergedBaseTables(baseTable, mergedBy)
            for (item in baseTables) {
                synchronizedMap[item] = true
            }
            scope.synchronizeMergedExports(baseTables)
        }
    }

    private fun mergedBaseTables(
        baseTable: BaseTableSymbol,
        mergedBy: MergedBaseQueryImpl<*>
    ): List<BaseTableSymbol> {
        val baseTables = ArrayList<BaseTableSymbol>()
        baseTables.add(baseTable)
        val cte = baseTable.isCte
        for (itemQuery in mergedBy.expandedQueries) {
            baseTables.add(mergedBy.itemBaseTable(itemQuery, cte))
        }
        return baseTables
    }

    private fun state(): State {
        var state = this.state
        if (state == null) {
            state = State()
            this.state = state
        }
        return state
    }

    private class State {

        val scopeMap: MutableMap<AbstractMutableStatementImpl, BaseQueryScope> = IdentityHashMap()

        val scopeMapByQuery: MutableMap<ConfigurableBaseQuery<*>, BaseQueryScope> = IdentityHashMap()

        val scopeMapByBaseTable: MutableMap<BaseTableSymbol, BaseQueryScope> = IdentityHashMap()
    }
}
