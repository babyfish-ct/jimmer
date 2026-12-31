package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableAliasScope
import org.babyfish.jimmer.sql.ast.impl.table.TableAliases
import org.babyfish.jimmer.sql.runtime.TableUsedState

class TableUsages(
    val rootTables: List<RealTable>,
    private val tableStateMap: Map<RealTable, TableUsedState>
) {

    fun applyUsedStatesTo(astContext: AstContext) {
        for ((table, state) in tableStateMap) {
            when (state) {
                TableUsedState.USED -> astContext.useTable(table)
                TableUsedState.ID_ONLY -> astContext.useTableId(table)
                else -> {}
            }
        }
    }

    fun allocateAndBindAliases(astContext: AstContext) {
        allocateAndBindAliases(astContext, null)
    }

    internal fun allocateAndBindAliases(
        astContext: AstContext,
        cteTableDependencies: CteTableDependencies?
    ): TableAliases {
        val aliases = allocateAliases(cteTableDependencies)
        bindAliases(astContext, aliases)
        return aliases
    }

    internal fun allocateAliases(cteTableDependencies: CteTableDependencies?): TableAliases {
        val aliasRootTables = cteTableDependencies?.aliasRootTables() ?: emptyList()
        return TableAliases.allocate(
            if (aliasRootTables.isNotEmpty()) aliasRootTables else rootTables,
            tableStateMap
        )
    }

    fun bindAliases(astContext: AstContext, aliases: TableAliases) {
        val aliasScope: TableAliasScope = astContext.beginTableAliasScope(
            maxOf(rootTables.size, tableStateMap.size),
            aliases.aliasCount
        )
        for (rootTable in rootTables) {
            aliasScope.applyAliases(rootTable, aliases)
        }
    }

    companion object {

        @JvmField
        val EMPTY = TableUsages(emptyList(), emptyMap())
    }
}
