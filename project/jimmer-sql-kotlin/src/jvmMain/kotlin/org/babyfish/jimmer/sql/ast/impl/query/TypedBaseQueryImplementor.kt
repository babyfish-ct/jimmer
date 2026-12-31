package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.TypedBaseQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface TypedBaseQueryImplementor<T : TableLike<*>> :
    TypedBaseQuery<T>, TypedQueryImplementor {

    fun resolveRootTable(table: Table<*>): TableImplementor<*>?

    fun firstConfigurableQuery(): ConfigurableBaseQueryImpl<*>

    fun collectConfigurableQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>)

    fun collectCteDependencyQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>)

    fun applyGlobalFilters(astContext: AstContext, level: FilterLevel, queryAnalysis: QueryAnalysis)

    fun acceptBaseTableReference(visitor: AstVisitor) {
        val mergedBy = getMergedBy()
        (mergedBy ?: this).accept(visitor)
    }

    fun getMergedBy(): MergedBaseQueryImpl<T>?

    fun setMergedBy(mergedBaseQuery: MergedBaseQueryImpl<T>?)

    fun getBaseTableFactory(): BaseTableFactory<*, *>?

    fun asBaseTableSymbol(selectionLayout: BaseTableSelectionLayout?, cte: Boolean): BaseTableSymbol

    fun asBaseTable(selectionLayout: BaseTableSelectionLayout?, cte: Boolean): T
}
