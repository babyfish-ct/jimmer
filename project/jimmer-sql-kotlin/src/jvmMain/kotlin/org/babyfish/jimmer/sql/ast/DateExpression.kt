package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import java.util.Date

interface DateExpression<T> : ComparableExpression<T>
where T : Date, T : Comparable<Date> {

    @NewChain
    fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T>

    @NewChain
    fun plus(value: Long, timeUnit: SqlTimeUnit): DateExpression<T> =
        plus(Expression.value(value), timeUnit)

    @NewChain
    fun minus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T> {
        if (value is NumericExpression<*>) {
            return plus((value as NumericExpression<Long>).unaryMinus(), timeUnit)
        }
        return plus(Expression.numeric().sql(Long::class.javaObjectType, "-%e", value), timeUnit)
    }

    @NewChain
    fun minus(value: Long, timeUnit: SqlTimeUnit): DateExpression<T> =
        plus(-value, timeUnit)

    @NewChain
    fun diff(other: DateExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float>

    @NewChain
    fun diff(other: T, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        diff(Expression.value(other), timeUnit)

    override fun coalesce(defaultValue: T): DateExpression<T>

    override fun coalesce(defaultExpr: Expression<T>): DateExpression<T>

    override fun coalesceBuilder(): CoalesceBuilder.Dt<T>
}
