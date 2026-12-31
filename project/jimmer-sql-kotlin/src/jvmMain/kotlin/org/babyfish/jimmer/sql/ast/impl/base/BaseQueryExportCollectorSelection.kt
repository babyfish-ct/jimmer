package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.meta.FormulaTemplate

class BaseQueryExportCollectorSelection(
    export: BaseQueryExport,
    index: Int,
    rootRealTable: RealTable?
) : BaseQueryExportSelection(export, index, rootRealTable) {

    fun requireColumnIndex(table: RealTable, columnName: String, foreignKeyInBaseQuery: Boolean): Int =
        export
            .requireColumn(this, tableKeys(table), columnName, foreignKeyInBaseQuery)
            .index

    fun requireJoinKeyColumnIndex(table: RealTable, columnName: String, foreignKeyInBaseQuery: Boolean): Int =
        export
            .requireJoinKeyColumn(this, tableKeys(table), columnName, foreignKeyInBaseQuery)
            .index

    fun requireFormulaIndex(table: RealTable, formula: FormulaTemplate): Int =
        export
            .requireFormula(this, tableKeys(table), formula)
            .index

    fun requireExpressionIndex(): Int = export.requireExpressionIndex(this)
}
