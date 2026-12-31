package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.util.Collections.emptyMap

class BaseQueryExports(
    private val renderMapByQuery: Map<ConfigurableBaseQuery<*>, BaseSelectionAliasRender>,
    private val resolverMapByBaseTable: Map<BaseTableSymbol, BaseQueryExportResolver>,
    private val canonicalBaseTableMap: Map<BaseTableSymbol, BaseTableSymbol>
) {

    fun exportSelection(baseTableOwner: BaseTableOwner?): BaseQueryExportSelection? {
        if (baseTableOwner == null) {
            return null
        }
        var owner = baseTableOwner
        val recursive = owner.baseTable.recursive
        if (recursive != null) {
            owner = BaseTableOwner(recursive, owner.index)
        }
        val baseTable = owner.baseTable
        val canonical = canonical(baseTable)
        if (canonical !== baseTable) {
            owner = BaseTableOwner(canonical, owner.index)
        }
        val resolver = resolver(owner.baseTable) ?: return null
        return resolver.exportSelectionOrNull(owner)
    }

    fun baseSelectionRender(query: ConfigurableBaseQuery<*>?): BaseSelectionAliasRender? =
        if (query != null) renderMapByQuery[query] else null

    private fun resolver(baseTable: BaseTableSymbol): BaseQueryExportResolver? {
        val direct = resolverMapByBaseTable[baseTable]
        if (direct != null) {
            return direct
        }
        var parent = baseTable.parent
        while (parent != null) {
            if (parent is BaseTableSymbol) {
                val resolver = resolverMapByBaseTable[canonical(parent)]
                if (resolver != null) {
                    return resolver
                }
            }
            parent = TableUtils.parent(parent)
        }
        return null
    }

    private fun canonical(baseTable: BaseTableSymbol): BaseTableSymbol {
        val canonical = canonicalBaseTableMap[baseTable]
        return canonical ?: baseTable
    }

    companion object {

        @JvmField
        val EMPTY: BaseQueryExports = BaseQueryExports(emptyMap(), emptyMap(), emptyMap())
    }
}
