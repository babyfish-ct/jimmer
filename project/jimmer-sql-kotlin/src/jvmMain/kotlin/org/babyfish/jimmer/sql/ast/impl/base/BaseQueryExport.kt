package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import java.util.LinkedHashMap

class BaseQueryExport(
    private val columnIndexSequence: ColumnIndexSequence,
    val realBaseTable: RealTable
) {

    private val selectionExportMap: MutableMap<Int, SelectionExport> = LinkedHashMap()

    private val selectionMap: MutableMap<Int, BaseQueryExportSelection> = LinkedHashMap()

    fun isEmpty(): Boolean = selectionExportMap.isEmpty()

    fun selection(selectionIndex: Int, rootRealTable: RealTable?): BaseQueryExportSelection =
        selectionMap.getOrPut(selectionIndex) {
            BaseQueryExportSelection(this, selectionIndex, rootRealTable)
        }

    fun requireSelection(
        selectionIndex: Int,
        rootRealTable: RealTable?
    ): BaseQueryExportCollectorSelection {
        val existing = selection(selectionIndex, rootRealTable)
        if (existing is BaseQueryExportCollectorSelection) {
            return existing
        }
        val collectorSelection =
            BaseQueryExportCollectorSelection(this, selectionIndex, rootRealTable)
        selectionMap[selectionIndex] = collectorSelection
        return collectorSelection
    }

    fun selectionOrNull(selectionIndex: Int): BaseQueryExportSelection? {
        if (!selectionExportMap.containsKey(selectionIndex)) {
            return null
        }
        return selectionMap[selectionIndex]
    }

    fun prepareSelections(scope: BaseQueryScope) {
        val baseTable =
            realBaseTable.tableLikeImplementor as BaseTableImplementor
        for (selectionIndex in selectionExportMap.keys) {
            selection(selectionIndex, scope.rootRealTable(baseTable, selectionIndex))
        }
    }

    fun column(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        name: String,
        foreignKeyInBaseQuery: Boolean
    ): BaseQueryExportColumn? =
        selectionExportMap[selection.index]!!.columnOrNull(
            tableKeys,
            name,
            foreignKeyInBaseQuery
        )

    fun requireColumn(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        name: String,
        foreignKeyInBaseQuery: Boolean
    ): BaseQueryExportColumn =
        requireSelectionExport(selection.index).column(
            tableKeys,
            name,
            foreignKeyInBaseQuery,
            BaseQueryExportColumnRole.SELECTION
        )

    fun columnIndexOrNull(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        name: String,
        foreignKeyInBaseQuery: Boolean
    ): Int? {
        val export = selectionExportMap[selection.index] ?: return null
        val column = export.columnOrNull(tableKeys, name, foreignKeyInBaseQuery)
        return column?.index
    }

    fun requireJoinKeyColumn(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        name: String,
        foreignKeyInBaseQuery: Boolean
    ): BaseQueryExportColumn =
        requireSelectionExport(selection.index).column(
            tableKeys,
            name,
            foreignKeyInBaseQuery,
            BaseQueryExportColumnRole.JOIN_KEY
        )

    fun formula(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        formula: FormulaTemplate
    ): BaseQueryExportColumn? =
        selectionExportMap[selection.index]!!.formulaOrNull(tableKeys, formula)

    fun requireFormula(
        selection: BaseQueryExportSelection,
        tableKeys: List<RealTable.Key>,
        formula: FormulaTemplate
    ): BaseQueryExportColumn =
        requireSelectionExport(selection.index).formula(tableKeys, formula)

    fun columns(selectionIndex: Int): Collection<BaseQueryExportColumn> {
        val export = selectionExportMap[selectionIndex]
        return export?.columns() ?: emptyList()
    }

    fun expressionIndex(selection: BaseQueryExportSelection): Int =
        selectionExportMap[selection.index]!!.expressionIndex()

    fun requireExpressionIndex(selection: BaseQueryExportSelection): Int =
        requireSelectionExport(selection.index).requireExpressionIndex()

    fun nextColumnIndex(): Int = columnIndexSequence.next()

    fun copyMissingFrom(source: BaseQueryExport) {
        for (e in source.selectionExportMap.entries) {
            requireSelectionExport(e.key).copyMissingFrom(e.value)
        }
    }

    fun overwriteFrom(source: BaseQueryExport) {
        for (e in source.selectionExportMap.entries) {
            requireSelectionExport(e.key).overwriteFrom(e.value)
        }
    }

    private fun requireSelectionExport(selectionIndex: Int): SelectionExport {
        val existing = selectionExportMap[selectionIndex]
        if (existing != null) {
            return existing
        }
        val export = SelectionExport()
        selectionExportMap[selectionIndex] = export
        return export
    }

    class ColumnIndexSequence {

        private var value: Int = 0

        fun next(): Int = ++value
    }

    private inner class SelectionExport {

        private val columnMap: MutableMap<BaseQueryExportColumn.Key, BaseQueryExportColumn> = LinkedHashMap()

        private var expressionIndexValue: Int? = null

        fun column(
            tableKeys: List<RealTable.Key>,
            name: String,
            foreignKeyInBaseQuery: Boolean,
            role: BaseQueryExportColumnRole
        ): BaseQueryExportColumn {
            val key = BaseQueryExportColumn.Key(tableKeys, name, null, foreignKeyInBaseQuery)
            val existing = columnMap[key]
            if (existing != null) {
                return existing
            }
            val compatible = compatibleColumn(tableKeys, name)
            if (compatible != null) {
                return compatible
            }
            val column = BaseQueryExportColumn(
                tableKeys,
                name,
                foreignKeyInBaseQuery,
                role,
                nextColumnIndex()
            )
            columnMap[key] = column
            return column
        }

        fun columnOrNull(
            tableKeys: List<RealTable.Key>,
            name: String,
            foreignKeyInBaseQuery: Boolean
        ): BaseQueryExportColumn? {
            val key = BaseQueryExportColumn.Key(tableKeys, name, null, foreignKeyInBaseQuery)
            val column = columnMap[key]
            return column ?: compatibleColumn(tableKeys, name)
        }

        fun formula(tableKeys: List<RealTable.Key>, formula: FormulaTemplate): BaseQueryExportColumn {
            val key = BaseQueryExportColumn.Key(tableKeys, null, formula, false)
            val existing = columnMap[key]
            if (existing != null) {
                return existing
            }
            val column = BaseQueryExportColumn(tableKeys, formula, nextColumnIndex())
            columnMap[key] = column
            return column
        }

        fun formulaOrNull(tableKeys: List<RealTable.Key>, formula: FormulaTemplate): BaseQueryExportColumn? {
            val key = BaseQueryExportColumn.Key(tableKeys, null, formula, false)
            return columnMap[key]
        }

        fun expressionIndex(): Int = expressionIndexValue!!

        fun requireExpressionIndex(): Int {
            expressionIndexValue?.let { return it }
            val index = nextColumnIndex()
            expressionIndexValue = index
            return index
        }

        fun columns(): Collection<BaseQueryExportColumn> = columnMap.values

        fun copyMissingFrom(source: SelectionExport) {
            for (column in source.columnMap.values) {
                val key = column.key()
                if (!columnMap.containsKey(key)) {
                    columnMap[key] = column
                }
            }
            if (expressionIndexValue == null) {
                expressionIndexValue = source.expressionIndexValue
            }
        }

        fun overwriteFrom(source: SelectionExport) {
            for (column in source.columnMap.values) {
                columnMap[column.key()] = column
            }
            expressionIndexValue = source.expressionIndexValue
        }

        private fun compatibleColumn(tableKeys: List<RealTable.Key>, name: String): BaseQueryExportColumn? {
            for (column in columnMap.values) {
                if (column.formula == null &&
                    column.tableKeys == tableKeys &&
                    name == column.name
                ) {
                    return column
                }
            }
            return null
        }
    }
}
