package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.TemporalExpression
import java.time.temporal.Temporal

interface TemporalExpressionImplementor<T> : ComparableExpressionImplementor<T>, TemporalExpression<T>
    where T : Temporal, T : Comparable<*> {

    override fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        TemporalPlusExpression(this, value, timeUnit)

    override fun diff(other: TemporalExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        TemporalDiffExpression(this, other, timeUnit)

    override fun coalesce(defaultExpr: Expression<T>): TemporalExpression<T> =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesce(defaultValue: T): TemporalExpression<T> =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesceBuilder(): CoalesceBuilder.Tp<T> =
        CoalesceBuilder.Tp(this)
}
