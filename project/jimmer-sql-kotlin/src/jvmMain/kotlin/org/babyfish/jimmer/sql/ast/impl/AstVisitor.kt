package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.query.QueryAnalysis
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field

abstract class AstVisitor(
    val astContext: AstContext,
    queryAnalysis: QueryAnalysis?
) {

    val queryRenderContext: QueryRenderContext? =
        if (queryAnalysis != null) {
            QueryRenderContext.forAnalysis(astContext, queryAnalysis)
        } else {
            null
        }

    constructor(astContext: AstContext) : this(astContext, null)

    open fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
    }

    open fun visitPropExpression(table: RealTable, expression: PropExpressionImplementor<*>) {
        visitTableReference(table, expression.prop, expression.isRawId)
    }

    fun realTableForAnalysis(tableLikeImplementor: TableLikeImplementor<*>): RealTable =
        if (queryRenderContext != null) {
            tableLikeImplementor.realTableForAnalysis(queryRenderContext)
        } else {
            tableLikeImplementor.realTable(astContext)
        }

    open fun visitTableFetcherField(table: RealTable, field: Field) {
        visitTableReference(table, field.prop, field.isRawId)
    }

    open fun visitTableFetcher(table: RealTable, fetcher: Fetcher<*>) {
    }

    open fun visitBaseTableExpression(baseTableOwner: BaseTableOwner) {
    }

    open fun visitBaseTableExpression(baseTableOwner: BaseTableOwner, expression: Expression<*>) {
        visitBaseTableExpression(baseTableOwner)
    }

    open fun visitSaveInputValue(prop: ImmutableProp) {
    }

    open fun visitStatement(statement: AbstractMutableStatementImpl) {
    }

    open fun visitSubQuery(subQuery: TypedSubQuery<*>): Boolean = true

    open fun visitAggregation(functionName: String, expression: Expression<*>, prefix: String?) {
        (expression as Ast).accept(this)
    }
}
