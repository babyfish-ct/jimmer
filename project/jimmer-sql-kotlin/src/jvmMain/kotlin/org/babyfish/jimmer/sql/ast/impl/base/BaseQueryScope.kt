package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.query.QueryAnalysisContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.table.Table
import java.util.IdentityHashMap
import java.util.LinkedHashMap

class BaseQueryScope(
    val ctx: QueryAnalysisContext
) {

    private val exportMap: MutableMap<RealTable, BaseQueryExport> = LinkedHashMap()

    private val exportMapByBaseTable: MutableMap<BaseTableSymbol, BaseQueryExport> =
        IdentityHashMap()

    private val columnIndexSequence = BaseQueryExport.ColumnIndexSequence()

    fun requireExportSelection(baseTableOwner: BaseTableOwner): BaseQueryExportCollectorSelection? {
        val baseTable = ctx.resolveBaseTable(baseTableOwner.baseTable) ?: return null
        val realBaseTable = ctx.realTable(baseTable)
        val export = exportMap[realBaseTable] ?: BaseQueryExport(columnIndexSequence, realBaseTable)
            .also { exportMap[realBaseTable] = it }
        exportMapByBaseTable[baseTableOwner.baseTable] = export
        return export.requireSelection(baseTableOwner.index, rootRealTable(baseTable, baseTableOwner.index))
    }

    fun synchronizeMergedExports(baseTables: List<BaseTableSymbol>) {
        var canonical: BaseQueryExport? = null
        for (baseTable in baseTables) {
            val export = exportOrNull(baseTable) ?: continue
            if (canonical == null) {
                canonical = export
            } else {
                canonical.copyMissingFrom(export)
            }
        }
        val canonicalExport = canonical ?: return
        for (baseTable in baseTables) {
            export(baseTable)?.overwriteFrom(canonicalExport)
        }
    }

    fun rootRealTable(baseTable: BaseTableImplementor, selectionIndex: Int): RealTable? {
        val selection = baseTable.selections[selectionIndex]
        if (selection !is Table<*>) {
            return null
        }
        val owner = BaseTableOwner.of(selection)
        val resolved = if (owner != null) ctx.resolve(owner, selection) else ctx.resolve(selection)
        return ctx.realTable(resolved!!)
    }

    private fun export(baseTableSymbol: BaseTableSymbol): BaseQueryExport? {
        val baseTable = ctx.resolveBaseTable(baseTableSymbol) ?: return null
        val realBaseTable = ctx.realTable(baseTable)
        val export = exportMap[realBaseTable] ?: BaseQueryExport(columnIndexSequence, realBaseTable)
            .also { exportMap[realBaseTable] = it }
        exportMapByBaseTable[baseTableSymbol] = export
        return export
    }

    fun exportOrNull(baseTableSymbol: BaseTableSymbol): BaseQueryExport? {
        val direct = exportMapByBaseTable[baseTableSymbol]
        if (direct != null) {
            return direct
        }
        val baseTable = ctx.resolveBaseTable(baseTableSymbol) ?: return null
        val export = exportMap[ctx.realTable(baseTable)]
        if (export != null) {
            exportMapByBaseTable[baseTableSymbol] = export
        }
        return export
    }

    fun prepareExports() {
        for (export in exportMap.values) {
            export.prepareSelections(this)
        }
    }
}
