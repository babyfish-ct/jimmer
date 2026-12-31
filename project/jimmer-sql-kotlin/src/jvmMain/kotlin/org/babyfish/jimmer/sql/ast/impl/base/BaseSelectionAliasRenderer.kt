package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.SqlBuilder

class BaseSelectionAliasRenderer(
    private val exportMap: Map<BaseTableSymbol, BaseQueryExport>,
    private val canonicalBaseTableMap: Map<BaseTableSymbol, BaseTableSymbol>,
    baseTableSymbol: BaseTableSymbol
) : BaseSelectionAliasRender {

    private val cte: Boolean = baseTableSymbol.isCte

    override fun render(index: Int, selection: Selection<*>, builder: SqlBuilder) {
        val realBaseTable = builder.astContext.renderedRealBaseTable
        val export = export(
            (realBaseTable.tableLikeImplementor as BaseTableImplementor).toSymbol()
        )
        if (export == null || export.isEmpty()) {
            if (index == 0) {
                builder.separator().sql(if (cte) "1" else "1 as c0")
            }
            return
        }
        val exportSelection = export.selectionOrNull(index) ?: return
        if (selection is Expression<*>) {
            builder.separator()
            val query =
                (realBaseTable.tableLikeImplementor as BaseTableImplementor).toSymbol().query
            val rootless = query.mutableQuery.tableLikeImplementor == null
            var castType: String? = null
            if (rootless) {
                castType = builder.sqlClient().dialect.getRootlessSelectionCastType(
                    Classes.primitiveTypeOf((selection as ExpressionImplementor<*>).type)
                )
            }
            if (castType != null) {
                builder.sql("cast(")
            }
            (selection as Ast).renderTo(builder)
            if (castType != null) {
                builder.sql(" as ").sql(castType).sql(")")
            }
            if (!cte) {
                builder.sql(
                    if (rootless) " as c" else " c"
                ).sql(exportSelection.expressionIndex().toString())
            }
            return
        }
        val queryRenderContext = builder.queryRenderContext!!
        val realTable = TableProxies.resolve(selection as Table<*>, builder.astContext)
            .realTable(queryRenderContext)
        val sourceOwner = BaseTableOwner.of(selection as Table<*>)
        val readSupport = queryRenderContext.getBaseQueryReadSupport()
        for (column in exportSelection.columns()) {
            var childTable = childTableByKeys(realTable, column.tableKeys)
            val formula = column.formula
            val sourceRead = if (sourceOwner == null) null else if (formula != null) {
                readSupport.formula(sourceOwner, childTable, formula)
            } else {
                readSupport.column(
                    sourceOwner,
                    childTable,
                    column.name!!,
                    column.isForeignKeyInBaseQuery
                )
            }
            if (column.isForeignKeyInBaseQuery) {
                val newChildTable = childTable.parent
                if (newChildTable != null) {
                    childTable = newChildTable
                }
            }
            val alias = builder.alias(childTable)
            builder.separator()
            if (sourceRead != null) {
                builder
                    .sql(builder.alias(sourceRead.realBaseTable))
                    .sql(".c")
                    .sql(sourceRead.index(0).toString())
            } else if (formula != null) {
                builder.sql(formula.toSql(alias))
            } else {
                builder
                    .sql(alias)
                    .sql(".")
                    .sql(column.name!!)
            }
            if (!cte) {
                builder.sql(" c").sql(column.index.toString())
            }
        }
    }

    override fun renderCteColumns(realBaseTable: RealTable, builder: SqlBuilder) {
        val baseTableImplementor =
            realBaseTable.tableLikeImplementor as BaseTableImplementor
        val query = baseTableImplementor.toSymbol().query
        val selections = query.getSelections()
        val size = selections.size
        val export = export(baseTableImplementor.toSymbol())
        builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
        if (export == null || export.isEmpty()) {
            builder.sql("c0").leave()
            return
        }
        for (i in 0 until size) {
            val selection = selections[i]
            val exportSelection = export.selectionOrNull(i) ?: continue
            if (selection is Expression<*>) {
                builder.separator().sql("c").sql(exportSelection.expressionIndex().toString())
            } else {
                for (column in exportSelection.columns()) {
                    builder.separator().sql("c").sql(column.index.toString())
                }
            }
        }
        builder.leave()
    }

    private fun export(baseTable: BaseTableSymbol): BaseQueryExport? {
        val canonical = canonicalBaseTableMap[baseTable]
        return exportMap[canonical ?: baseTable]
    }

    companion object {

        private fun childTableByKeys(table: RealTable, keys: List<RealTable.Key>): RealTable {
            var t = table
            for (key in keys) {
                t = t.child(key)
            }
            return t
        }
    }
}
