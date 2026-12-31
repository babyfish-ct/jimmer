package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import java.time.temporal.Temporal

interface TemporalExpression<T> : ComparableExpression<T>
where T : Temporal, T : Comparable<*> {

    @NewChain
    fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T>

    @NewChain
    fun plus(value: Long, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        plus(Expression.value(value), timeUnit)

    @NewChain
    fun minus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T> {
        if (value is NumericExpression<*>) {
            return plus((value as NumericExpression<Long>).unaryMinus(), timeUnit)
        }
        return plus(Expression.numeric().sql(Long::class.javaObjectType, "-%e", value), timeUnit)
    }

    @NewChain
    fun minus(value: Long, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        plus(-value, timeUnit)

    fun diff(other: TemporalExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float>

    fun diff(other: T, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        diff(Expression.value(other), timeUnit)

    override fun coalesce(defaultValue: T): TemporalExpression<T>

    override fun coalesce(defaultExpr: Expression<T>): TemporalExpression<T>

    override fun coalesceBuilder(): CoalesceBuilder.Tp<T>
}
