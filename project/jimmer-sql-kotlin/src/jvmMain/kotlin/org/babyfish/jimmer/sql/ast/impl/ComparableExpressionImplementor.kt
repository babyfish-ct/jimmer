package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate

interface ComparableExpressionImplementor<T : Comparable<*>> : ComparableExpression<T>, ExpressionImplementor<T> {

    override fun lt(other: Expression<T>): Predicate =
        ComparisonPredicate.Lt(
            this,
            ParameterUtils.validate("lt", "other", other)
        )

    override fun lt(other: T): Predicate =
        ComparisonPredicate.Lt(
            this,
            Literals.comparable(
                ParameterUtils.validate("lt", "other", other)
            )
        )

    override fun le(other: Expression<T>): Predicate =
        ComparisonPredicate.Le(
            this,
            ParameterUtils.validate("le", "other", other)
        )

    override fun le(other: T): Predicate =
        ComparisonPredicate.Le(
            this,
            Literals.comparable(
                ParameterUtils.validate("le", "other", other)
            )
        )

    override fun gt(other: Expression<T>): Predicate =
        ComparisonPredicate.Gt(
            this,
            ParameterUtils.validate("gt", "other", other)
        )

    override fun gt(other: T): Predicate =
        ComparisonPredicate.Gt(
            this,
            Literals.comparable(
                ParameterUtils.validate("gt", "other", other)
            )
        )

    override fun ge(other: Expression<T>): Predicate =
        ComparisonPredicate.Ge(
            this,
            ParameterUtils.validate("ge", "other", other)
        )

    override fun ge(other: T): Predicate =
        ComparisonPredicate.Ge(
            this,
            Literals.comparable(
                ParameterUtils.validate("ge", "other", other)
            )
        )

    override fun between(min: Expression<T>, max: Expression<T>): Predicate =
        BetweenPredicate(
            false,
            this,
            ParameterUtils.validate("between", "min", min),
            ParameterUtils.validate("between", "max", max)
        )

    override fun between(min: T, max: T): Predicate =
        BetweenPredicate(
            false,
            this,
            Literals.any(
                ParameterUtils.validate("between", "min", min)
            ),
            Literals.any(
                ParameterUtils.validate("between", "max", max)
            )
        )

    override fun notBetween(min: Expression<T>, max: Expression<T>): Predicate =
        BetweenPredicate(
            true,
            this,
            ParameterUtils.validate("notBetween", "min", min),
            ParameterUtils.validate("notBetween", "max", max)
        )

    override fun notBetween(min: T, max: T): Predicate =
        BetweenPredicate(
            true,
            this,
            Literals.any(
                ParameterUtils.validate("notBetween", "min", min)
            ),
            Literals.any(
                ParameterUtils.validate("notBetween", "max", max)
            )
        )

    override fun min(): ComparableExpression<T> =
        AggregationExpression.Min(this)

    override fun max(): ComparableExpression<T> =
        AggregationExpression.Max(this)

    override fun coalesce(defaultValue: T): ComparableExpression<T> =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesce(defaultExpr: Expression<T>): ComparableExpression<T> =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesceBuilder(): CoalesceBuilder.Cmp<T> =
        CoalesceBuilder.Cmp(this)
}
