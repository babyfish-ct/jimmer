package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import java.util.Date

interface DateExpressionImplementor<T> : ComparableExpressionImplementor<T>, DateExpression<T>
where T : Date, T : Comparable<Date> {

    override fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T> =
        DataPlusExpression(this, value, timeUnit)

    override fun diff(other: DateExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        DateDiffExpression(this, other, timeUnit)

    override fun coalesce(defaultExpr: Expression<T>): DateExpression<T> =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesce(defaultValue: T): DateExpression<T> =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesceBuilder(): CoalesceBuilder.Dt<T> =
        CoalesceBuilder.Dt(this)
}
