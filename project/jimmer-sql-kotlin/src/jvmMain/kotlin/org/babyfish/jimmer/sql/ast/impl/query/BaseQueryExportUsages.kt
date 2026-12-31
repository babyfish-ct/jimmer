package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.LinkedHashSet

internal class BaseQueryExportUsages(
    private val fullRowExports: Set<BaseTableOwner>,
    private val expressionExports: Set<BaseTableOwner>,
    private val tableReferenceUsageMap: Map<BaseTableOwner, List<TableReferenceUsage>>,
    private val canonicalBaseTableMap: Map<BaseTableSymbol, BaseTableSymbol>
) {

    fun isFullRowExportRequired(baseTableOwner: BaseTableOwner): Boolean =
        fullRowExports.contains(baseTableOwner)

    fun isExpressionExportRequired(baseTableOwner: BaseTableOwner): Boolean =
        expressionExports.contains(baseTableOwner)

    fun tableReferenceUsages(baseTableOwner: BaseTableOwner): List<TableReferenceUsage> =
        tableReferenceUsageMap[baseTableOwner] ?: Collections.emptyList()

    fun owners(): Set<BaseTableOwner> {
        if (fullRowExports.isEmpty() && expressionExports.isEmpty() && tableReferenceUsageMap.isEmpty()) {
            return Collections.emptySet()
        }
        val owners = LinkedHashSet<BaseTableOwner>()
        owners.addAll(fullRowExports)
        owners.addAll(expressionExports)
        owners.addAll(tableReferenceUsageMap.keys)
        return owners
    }

    fun canonicalBaseTableMap(): Map<BaseTableSymbol, BaseTableSymbol> = canonicalBaseTableMap

    class Builder {

        private var state: State? = null

        fun registerCanonicalOwner(owner: BaseTableOwner, canonicalOwner: BaseTableOwner) {
            val baseTable = owner.baseTable
            val canonicalBaseTable = canonicalOwner.baseTable
            if (baseTable !== canonicalBaseTable) {
                state().canonicalBaseTableMap[baseTable] = canonicalBaseTable
            }
        }

        fun requireFullRowExport(baseTableOwner: BaseTableOwner) {
            state().fullRowExports.addAll(expandedOwners(baseTableOwner))
        }

        fun requireExpressionExport(baseTableOwner: BaseTableOwner) {
            state().expressionExports.addAll(expandedOwners(baseTableOwner))
        }

        fun requireTableReference(baseTableOwner: BaseTableOwner, table: RealTable, prop: ImmutableProp, rawId: Boolean) {
            requireTableReference(baseTableOwner, table, prop, rawId, null)
        }

        fun requireTableColumns(
            baseTableOwner: BaseTableOwner,
            table: RealTable,
            prop: ImmutableProp,
            columnNames: Collection<String>
        ) {
            requireTableReference(baseTableOwner, table, prop, false, columnNames)
        }

        private fun requireTableReference(
            baseTableOwner: BaseTableOwner,
            table: RealTable,
            prop: ImmutableProp?,
            rawId: Boolean,
            columnNames: Collection<String>?
        ) {
            val usage = TableReferenceUsage(table, prop, rawId, columnNames)
            val tableReferenceUsageMap = state().tableReferenceUsageMap
            for (owner in expandedOwners(baseTableOwner)) {
                tableReferenceUsageMap
                    .computeIfAbsent(owner) { ArrayList() }
                    .add(usage)
            }
        }

        fun build(): BaseQueryExportUsages {
            val state = this.state ?: return EMPTY
            val fullRowExports = state.fullRowExports
            val expressionExports = state.expressionExports
            val sourceTableReferenceUsageMap = state.tableReferenceUsageMap
            val tableReferenceUsageMap = LinkedHashMap<BaseTableOwner, List<TableReferenceUsage>>()
            for ((key, value) in sourceTableReferenceUsageMap) {
                tableReferenceUsageMap[key] = ArrayList(value)
            }
            return BaseQueryExportUsages(
                LinkedHashSet(fullRowExports),
                LinkedHashSet(expressionExports),
                tableReferenceUsageMap,
                state.canonicalBaseTableMap
            )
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

            val fullRowExports: MutableSet<BaseTableOwner> = LinkedHashSet()

            val expressionExports: MutableSet<BaseTableOwner> = LinkedHashSet()

            val tableReferenceUsageMap: MutableMap<BaseTableOwner, MutableList<TableReferenceUsage>> =
                LinkedHashMap()

            val canonicalBaseTableMap: MutableMap<BaseTableSymbol, BaseTableSymbol> =
                IdentityHashMap()
        }

        companion object {

            private fun expandedOwners(baseTableOwner: BaseTableOwner): List<BaseTableOwner> {
                val baseTable = baseTableOwner.baseTable
                val mergedBy = MergedBaseQueryImpl.from(baseTable.query)
                    ?: return Collections.singletonList(baseTableOwner)
                val owners = ArrayList<BaseTableOwner>()
                owners.add(baseTableOwner)
                val cte = baseTable.isCte
                for (itemQuery in mergedBy.expandedQueries) {
                    owners.add(
                        BaseTableOwner(
                            mergedBy.itemBaseTable(itemQuery, cte),
                            baseTableOwner.index
                        )
                    )
                }
                return owners
            }
        }
    }

    class TableReferenceUsage(
        val table: RealTable,
        val prop: ImmutableProp?,
        val rawId: Boolean,
        columnNames: Collection<String>?
    ) {

        val columnNames: List<String>? =
            if (columnNames != null) ArrayList(columnNames) else null
    }

    companion object {

        @JvmField
        val EMPTY: BaseQueryExportUsages = BaseQueryExportUsages(
            Collections.emptySet(),
            Collections.emptySet(),
            Collections.emptyMap(),
            Collections.emptyMap()
        )
    }
}
