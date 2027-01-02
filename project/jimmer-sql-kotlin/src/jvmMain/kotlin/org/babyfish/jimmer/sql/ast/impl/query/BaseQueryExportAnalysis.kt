package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExportCollectorSelection
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.meta.SqlTemplate
import org.babyfish.jimmer.sql.meta.Storage

internal object BaseQueryExportAnalysis {

    @JvmStatic
    fun analyze(statement: AbstractMutableStatementImpl, analysis: QueryAnalyzer) {
        val tableLikeImplementor = statement.tableLikeImplementor
        if (tableLikeImplementor == null || !TableUtils.hasBaseTable(tableLikeImplementor)) {
            return
        }
        analyze(tableLikeImplementor, analysis)
    }

    @JvmStatic
    fun analyzeUsages(analysis: QueryAnalyzer) {
        for (baseTableOwner in analysis.baseQueryExportOwners()) {
            analyze(baseTableOwner, analysis)
        }
    }

    private fun analyze(tableLikeImplementor: TableLikeImplementor<*>, analysis: QueryAnalyzer) {
        if (tableLikeImplementor is BaseTableImplementor) {
            analyze(tableLikeImplementor, analysis)
        }
        if (!tableLikeImplementor.hasBaseTable() || tableLikeImplementor !is Iterable<*>) {
            return
        }
        for (child in tableLikeImplementor) {
            if (child is TableLikeImplementor<*>) {
                analyze(child, analysis)
            }
        }
    }

    private fun analyze(baseTableImplementor: BaseTableImplementor, analysis: QueryAnalyzer) {
        val ctx = analysis.analysisContext
        val selections = baseTableImplementor.selections
        val size = selections.size
        for (index in 0 until size) {
            val selection = selections[index]
            if (selection is Table<*>) {
                analyzeTableSelection(baseTableImplementor, selection, index, analysis, ctx)
            } else {
                analyzeExpressionSelection(baseTableImplementor, index, analysis)
            }
        }
    }

    private fun analyze(baseTableOwner: BaseTableOwner, analysis: QueryAnalyzer) {
        val ctx = analysis.analysisContext
        val baseTableImplementor = ctx.resolveBaseTable(baseTableOwner.baseTable)
        if (baseTableImplementor == null) {
            val selection = baseTableOwner.baseTable.selections[baseTableOwner.index]
            if (selection !is Table<*>) {
                analyzeExpressionSelection(baseTableOwner, analysis)
            }
            return
        }
        val selection = baseTableImplementor.selections[baseTableOwner.index]
        if (selection is Table<*>) {
            analyzeTableSelection(baseTableImplementor, selection, baseTableOwner.index, analysis, ctx)
        } else {
            analyzeExpressionSelection(baseTableOwner, analysis)
        }
    }

    private fun analyzeTableSelection(
        baseTableImplementor: BaseTableImplementor,
        table: Table<*>,
        index: Int,
        analysis: QueryAnalyzer,
        ctx: QueryAnalysisContext
    ) {
        val tableImplementor = ctx.resolve(table)
        val baseTableOwner = tableImplementor.baseTableOwner ?: return
        val exportSelection = analysis.requireBaseQueryExportSelection(baseTableOwner) ?: return
        val realTable = ctx.realTable(tableImplementor)
        val usages = analysis.tableReferenceUsages(baseTableOwner)
        val consumedUsages = BooleanArray(usages.size)
        val fullRow = analysis.isFullRowExportRequired(baseTableOwner) ||
            baseTableOwner.baseTable.query.isFullTableSelectionRequired()
        for (prop in tableImplementor.immutableType.selectableProps.values) {
            if (fullRow) {
                analyzeProp(realTable, tableImplementor, prop, false, false, exportSelection, ctx)
            }
            for (i in usages.indices) {
                val usage = usages[i]
                val usageProp = usage.prop
                if (consumedUsages[i] ||
                    usageProp != prop ||
                    !exportSelection.isRootTable(usage.table)
                ) {
                    continue
                }
                analyzeProp(
                    realTable,
                    tableImplementor,
                    usageProp,
                    usage.rawId,
                    usage.columnNames,
                    exportSelection,
                    ctx
                )
                consumedUsages[i] = true
            }
        }
        for (i in usages.indices) {
            if (!consumedUsages[i]) {
                analyzeTableReference(usages[i], exportSelection, ctx)
            }
        }
        for (childTable in realTable) {
            val childTableLike = childTable.tableLikeImplementor
            if (childTableLike !is TableImplementor<*>) {
                continue
            }
            val childTableImplementor = childTableLike
            var prop = childTableImplementor.joinProp ?: continue
            if (prop.sqlTemplate is JoinTemplate) {
                continue
            }
            if (childTableImplementor.isInverse || prop.isMiddleTableDefinition) {
                prop = tableImplementor.immutableType.idProp
            }
            if (!prop.isColumnDefinition) {
                continue
            }
            val definition = prop.getStorage<ColumnDefinition>(ctx.metadataStrategy)
            val size = definition.size()
            for (i in 0 until size) {
                exportSelection.requireJoinKeyColumnIndex(realTable, definition.name(i), false)
            }
        }
    }

    private fun analyzeExpressionSelection(
        baseTableImplementor: BaseTableImplementor,
        index: Int,
        analysis: QueryAnalyzer
    ) {
        analyzeExpressionSelection(BaseTableOwner(baseTableImplementor, index), analysis)
    }

    private fun analyzeExpressionSelection(baseTableOwner: BaseTableOwner, analysis: QueryAnalyzer) {
        if (analysis.isExpressionExportRequired(baseTableOwner)) {
            val exportSelection = analysis.requireBaseQueryExportSelection(baseTableOwner)
            if (exportSelection != null) {
                exportSelection.requireExpressionIndex()
            }
        }
    }

    private fun analyzeTableReference(
        usage: BaseQueryExportUsages.TableReferenceUsage,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ) {
        val table = usage.table
        val implementor = table.tableLikeImplementor
        if (implementor !is TableImplementor<*>) {
            return
        }
        if (usage.prop == null || !exportSelection.containsTable(table)) {
            return
        }
        if (!exportSelection.isRootTable(table)) {
            if (!isForeignKeyIdOnSelectedRow(
                    table,
                    implementor,
                    usage.prop,
                    usage.rawId,
                    exportSelection,
                    ctx
                )
            ) {
                return
            }
        }
        analyzeProp(
            table,
            implementor,
            usage.prop,
            usage.rawId,
            usage.columnNames,
            exportSelection,
            ctx
        )
    }

    private fun isForeignKeyIdOnSelectedRow(
        table: RealTable,
        tableImplementor: TableImplementor<*>,
        prop: ImmutableProp,
        rawId: Boolean,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ): Boolean {
        val joinProp = tableImplementor.joinProp
        return prop.isId &&
            joinProp != null &&
            joinProp.sqlTemplate !is JoinTemplate &&
            (rawId || TableUtils.isRawIdAllowed(tableImplementor, ctx.sqlClient)) &&
            !tableImplementor.isInverse &&
            !joinProp.isMiddleTableDefinition &&
            table.parent != null &&
            exportSelection.containsTable(table.parent!!)
    }

    private fun analyzeProp(
        table: RealTable,
        tableImplementor: TableImplementor<*>,
        prop: ImmutableProp,
        rawId: Boolean,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ) {
        analyzeProp(table, tableImplementor, prop, rawId, true, null, exportSelection, ctx)
    }

    private fun analyzeProp(
        table: RealTable,
        tableImplementor: TableImplementor<*>,
        prop: ImmutableProp,
        rawId: Boolean,
        idViewAllowed: Boolean,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ) {
        analyzeProp(table, tableImplementor, prop, rawId, idViewAllowed, null, exportSelection, ctx)
    }

    private fun analyzeProp(
        table: RealTable,
        tableImplementor: TableImplementor<*>,
        prop: ImmutableProp,
        rawId: Boolean,
        columnNames: List<String>?,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ) {
        analyzeProp(table, tableImplementor, prop, rawId, true, columnNames, exportSelection, ctx)
    }

    private fun analyzeProp(
        table: RealTable,
        tableImplementor: TableImplementor<*>,
        prop: ImmutableProp,
        rawId: Boolean,
        idViewAllowed: Boolean,
        columnNames: List<String>?,
        exportSelection: BaseQueryExportCollectorSelection,
        ctx: QueryAnalysisContext
    ) {
        val template = prop.sqlTemplate
        if (template is FormulaTemplate) {
            exportSelection.requireFormulaIndex(table, template)
            return
        }
        val storage = prop.getStorage<Storage>(ctx.metadataStrategy)
        if (storage is EmbeddedColumns && columnNames != null) {
            analyzeColumns(table, columnNames, false, exportSelection)
            return
        }
        if (storage !is ColumnDefinition) {
            return
        }
        val strategy = ctx.metadataStrategy
        val joinProp = tableImplementor.joinProp
        if (prop.isId &&
            joinProp != null &&
            joinProp.sqlTemplate !is JoinTemplate &&
            (rawId || idViewAllowed && TableUtils.isRawIdAllowed(tableImplementor, ctx.sqlClient)) &&
            !tableImplementor.isInverse &&
            !joinProp.isMiddleTableDefinition &&
            table.parent != null
        ) {
            val definition = joinProp.getStorage<ColumnDefinition>(strategy)
            analyzeColumns(table.parent!!, definition, true, exportSelection)
            return
        }
        analyzeColumns(table, storage, false, exportSelection)
    }

    private fun analyzeColumns(
        table: RealTable,
        definition: ColumnDefinition,
        foreignKeyInBaseQuery: Boolean,
        exportSelection: BaseQueryExportCollectorSelection
    ) {
        val size = definition.size()
        for (i in 0 until size) {
            exportSelection.requireColumnIndex(table, definition.name(i), foreignKeyInBaseQuery)
        }
    }

    private fun analyzeColumns(
        table: RealTable,
        columnNames: List<String>,
        foreignKeyInBaseQuery: Boolean,
        exportSelection: BaseQueryExportCollectorSelection
    ) {
        for (columnName in columnNames) {
            exportSelection.requireColumnIndex(table, columnName, foreignKeyInBaseQuery)
        }
    }
}
