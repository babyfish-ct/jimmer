package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap

internal object CteTableDependencyAnalyzer {

    @JvmStatic
    fun analyze(
        statements: List<AbstractMutableStatementImpl>,
        tableUsages: TableUsages,
        astContext: AstContext
    ): CteTableDependencies {
        if (statements.isEmpty()) {
            return CteTableDependencies.EMPTY
        }
        var declarationMap: MutableMap<AbstractMutableStatementImpl, List<CteTableDeclaration>>? = null
        for (statement in statements) {
            val tableLikeImplementor = statement.tableLikeImplementor
            if (tableLikeImplementor == null || !tableLikeImplementor.hasBaseTable()) {
                continue
            }
            val tables = collectRenderTables(tableLikeImplementor.realTable(astContext))
            if (tables.isNotEmpty()) {
                if (declarationMap == null) {
                    declarationMap = IdentityHashMap()
                }
                declarationMap[statement] = toDeclarations(tables)
            }
        }
        if (declarationMap == null) {
            return CteTableDependencies.EMPTY
        }
        val aliasRootTables = collectAliasRootTables(tableUsages.rootTables, astContext)
        return CteTableDependencies(
            declarationMap,
            aliasRootTables
        )
    }

    private fun collectRenderTables(table: RealTable): List<RealTable> {
        val state = State()
        state.collectCteTables(table)
        return state.result()
    }

    private fun collectAliasRootTables(rootTables: List<RealTable>, astContext: AstContext): List<RealTable> {
        val state = State()
        val orderedRootTables = ArrayList<RealTable>(rootTables.size)
        for (rootTable in rootTables) {
            state.collectCteDependencies(rootTable, astContext)
            orderedRootTables.addAll(state.drain())
            if (!state.isVisited(rootTable)) {
                orderedRootTables.add(rootTable)
                state.markVisited(rootTable)
            }
        }
        return orderedRootTables
    }

    private fun toDeclarations(tables: List<RealTable>): List<CteTableDeclaration> {
        val declarations = ArrayList<CteTableDeclaration>(tables.size)
        for (table in tables) {
            val baseTable = table.tableLikeImplementor as BaseTableImplementor
            declarations.add(CteTableDeclaration(table, baseTable.toSymbol(), baseTable.isRecursiveCte))
        }
        return declarations
    }

    private class State {

        private val cteTables = ArrayList<RealTable>()

        private val visiting: MutableSet<RealTable> =
            Collections.newSetFromMap(IdentityHashMap<RealTable, Boolean>())

        private val visited: MutableSet<RealTable> =
            Collections.newSetFromMap(IdentityHashMap<RealTable, Boolean>())

        fun result(): List<RealTable> = cteTables

        fun drain(): List<RealTable> {
            if (cteTables.isEmpty()) {
                return Collections.emptyList()
            }
            val tables = ArrayList(cteTables)
            cteTables.clear()
            return tables
        }

        fun isVisited(table: RealTable): Boolean = visited.contains(table)

        fun markVisited(table: RealTable) {
            visited.add(table)
        }

        fun collectCteTables(table: RealTable) {
            val tableLikeImplementor = table.tableLikeImplementor
            if (tableLikeImplementor is BaseTableImplementor) {
                if (tableLikeImplementor.recursive != null) {
                    for (child in table) {
                        collectCteTables(child)
                    }
                    return
                }
                if (tableLikeImplementor.isCte) {
                    collectCteTable(table)
                } else {
                    collectCteDependencies(
                        tableLikeImplementor.query,
                        AstContext(
                            tableLikeImplementor.query.getSqlClient(),
                            QueryRenderMode.WITHOUT_NESTED_BASE_TABLE_SORTING_AND_PAGING
                        )
                    )
                }
            }
            for (child in table) {
                collectCteTables(child)
            }
        }

        fun collectCteDependencies(table: RealTable, astContext: AstContext) {
            val tableLikeImplementor = table.tableLikeImplementor
            if (tableLikeImplementor !is BaseTableImplementor) {
                return
            }
            if (tableLikeImplementor.recursive != null) {
                return
            }
            if (!tableLikeImplementor.isCte) {
                collectCteDependencies(tableLikeImplementor.query, astContext)
                return
            }
            if (!visiting.add(table)) {
                return
            }
            collectCteDependencies(tableLikeImplementor.query, astContext)
            visiting.remove(table)
        }

        private fun collectCteTable(table: RealTable) {
            if (visited.contains(table) || !visiting.add(table)) {
                return
            }
            val baseTable = table.tableLikeImplementor as BaseTableImplementor
            if (baseTable.recursive != null) {
                visiting.remove(table)
                return
            }
            val astContext = AstContext(
                baseTable.query.getSqlClient(),
                QueryRenderMode.WITHOUT_NESTED_BASE_TABLE_SORTING_AND_PAGING
            )
            collectCteDependencies(baseTable.query, astContext)
            visiting.remove(table)
            visited.add(table)
            cteTables.add(table)
        }

        private fun collectCteDependencies(query: TypedBaseQueryImplementor<*>, astContext: AstContext) {
            val queries = ArrayList<ConfigurableBaseQueryImpl<*>>()
            query.collectCteDependencyQueries(queries)
            for (configurableQuery in queries) {
                collectCteDependencies(configurableQuery, astContext)
            }
        }

        private fun collectCteDependencies(query: ConfigurableBaseQueryImpl<*>, parentAstContext: AstContext) {
            val astContext = AstContext(
                parentAstContext.sqlClient,
                QueryRenderMode.WITHOUT_NESTED_BASE_TABLE_SORTING_AND_PAGING
            )
            astContext.pushStatement(query.mutableQuery)
            try {
                val tableLikeImplementor = query.mutableQuery.tableLikeImplementor
                if (tableLikeImplementor != null && tableLikeImplementor.hasBaseTable()) {
                    collectCteTables(tableLikeImplementor.realTable(astContext))
                }
            } finally {
                astContext.popStatement()
            }
        }
    }
}
