package org.babyfish.jimmer.sql.ast.impl.base

import java.util.IdentityHashMap

class BaseQueryExportResolver {

    private val exportMap: MutableMap<BaseTableSymbol, BaseQueryExport> = IdentityHashMap()

    fun put(baseTable: BaseTableSymbol, export: BaseQueryExport) {
        exportMap[baseTable] = export
    }

    fun exportSelectionOrNull(baseTableOwner: BaseTableOwner): BaseQueryExportSelection? {
        val export = exportMap[baseTableOwner.baseTable]
        return if (export != null) export.selectionOrNull(baseTableOwner.index) else null
    }

    fun baseSelectionRender(
        baseTable: BaseTableSymbol,
        canonicalBaseTableMap: Map<BaseTableSymbol, BaseTableSymbol>
    ): BaseSelectionAliasRender =
        BaseSelectionAliasRenderer(exportMap, canonicalBaseTableMap, baseTable)
}
