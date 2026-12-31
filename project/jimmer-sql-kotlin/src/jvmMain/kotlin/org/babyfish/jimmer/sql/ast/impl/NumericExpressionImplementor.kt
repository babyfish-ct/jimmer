package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import java.math.BigDecimal

interface NumericExpressionImplementor<N> : NumericExpression<N>, ComparableExpressionImplementor<N>
    where N : Number, N : Comparable<N> {

    override fun plus(other: Expression<N>): NumericExpression<N> =
        BinaryExpression.Plus(type, this, other)

    override fun plus(other: N): NumericExpression<N> =
        plus(Literals.number(other))

    override fun minus(other: Expression<N>): NumericExpression<N> =
        BinaryExpression.Minus(type, this, other)

    override fun minus(other: N): NumericExpression<N> =
        minus(Literals.number(other))

    override fun times(other: Expression<N>): NumericExpression<N> =
        BinaryExpression.Times(type, this, other)

    override fun times(other: N): NumericExpression<N> =
        times(Literals.number(other))

    override fun div(other: Expression<N>): NumericExpression<N> =
        BinaryExpression.Div(type, this, other)

    override fun div(other: N): NumericExpression<N> =
        div(Literals.number(other))

    override fun rem(other: Expression<N>): NumericExpression<N> =
        BinaryExpression.Rem(type, this, other)

    override fun rem(other: N): NumericExpression<N> =
        rem(Literals.number(other))

    override fun unaryMinus(): NumericExpression<N> =
        UnaryMinusExpression.of(this)

    override fun lt(other: Expression<N>): Predicate =
        ComparisonPredicate.Lt(this, other)

    override fun lt(other: N): Predicate =
        lt(Literals.number(other))

    override fun le(other: Expression<N>): Predicate =
        ComparisonPredicate.Le(this, other)

    override fun le(other: N): Predicate =
        le(Literals.number(other))

    override fun gt(other: Expression<N>): Predicate =
        ComparisonPredicate.Gt(this, other)

    override fun gt(other: N): Predicate =
        gt(Literals.number(other))

    override fun ge(other: Expression<N>): Predicate =
        ComparisonPredicate.Ge(this, other)

    override fun ge(other: N): Predicate =
        ge(Literals.number(other))

    override fun between(min: Expression<N>, max: Expression<N>): Predicate =
        BetweenPredicate(false, this, min, max)

    override fun between(min: N, max: N): Predicate =
        BetweenPredicate(false, this, Literals.any(min), Literals.any(max))

    override fun notBetween(min: Expression<N>, max: Expression<N>): Predicate =
        BetweenPredicate(true, this, min, max)

    override fun notBetween(min: N, max: N): Predicate =
        BetweenPredicate(true, this, Literals.any(min), Literals.any(max))

    override fun sum(): NumericExpression<N> =
        AggregationExpression.Sum<N>(this)

    override fun sumAsLong(): NumericExpression<Long> {
        val boxedType = Classes.boxTypeOf(type)
        if (boxedType == Byte::class.javaObjectType ||
            boxedType == Short::class.javaObjectType ||
            boxedType == Int::class.javaObjectType ||
            boxedType == Long::class.javaObjectType
        ) {
            return AggregationExpression.SumAsLong(this)
        }
        throw IllegalStateException(
            "The type of current expression is not integer"
        )
    }

    override fun min(): NumericExpression<N> =
        AggregationExpression.MinNumber<N>(this)

    override fun max(): NumericExpression<N> =
        AggregationExpression.MaxNumber<N>(this)

    override fun avg(): NumericExpression<Double> =
        AggregationExpression.Avg(this)

    override fun avgAsDecimal(): NumericExpression<BigDecimal> =
        AggregationExpression.AvgAsDecimal(this)

    override fun coalesce(defaultValue: N): NumericExpression<N> =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesce(defaultExpr: Expression<N>): NumericExpression<N> =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesceBuilder(): CoalesceBuilder.Num<N> =
        CoalesceBuilder.Num(this)
}
