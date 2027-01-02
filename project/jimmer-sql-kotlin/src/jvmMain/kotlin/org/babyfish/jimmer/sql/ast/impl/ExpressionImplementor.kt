package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery

interface ExpressionImplementor<T> : Expression<T> {

    val type: Class<T>

    fun precedence(): Int

    override fun eq(other: Expression<T>): Predicate {
        if (other is NullExpression<*>) {
            return isNull()
        }
        if (this is NullExpression<*>) {
            return other.isNull()
        }
        return ComparisonPredicate.Eq(this, other)
    }

    override fun eq(other: T?): Predicate {
        if (other == null) {
            return isNull()
        }
        return eq(Literals.any<T>(other))
    }

    override fun ne(other: Expression<T>): Predicate {
        if (other is NullExpression<*>) {
            return isNotNull()
        }
        if (this is NullExpression<*>) {
            return other.isNotNull()
        }
        return ComparisonPredicate.Ne(this, other)
    }

    override fun ne(other: T?): Predicate {
        if (other == null) {
            return isNotNull()
        }
        return ne(Literals.any<T>(other))
    }

    override fun isNull(): Predicate =
        NullityPredicate(this, false)

    override fun isNotNull(): Predicate =
        NullityPredicate(this, true)

    override fun `in`(values: Collection<@JvmSuppressWildcards T>): Predicate =
        InCollectionPredicate(
            this,
            ParameterUtils.validate("in", "values", values),
            false,
            false
        )

    override fun notIn(values: Collection<@JvmSuppressWildcards T>): Predicate =
        InCollectionPredicate(
            this,
            ParameterUtils.validate("notIn", "values", values),
            false,
            true
        )

    override fun nullableIn(values: Collection<@JvmSuppressWildcards T>): Predicate =
        InCollectionPredicate(
            this,
            ParameterUtils.validate("in", "values", values),
            true,
            false
        )

    override fun nullableNotIn(values: Collection<@JvmSuppressWildcards T>): Predicate =
        InCollectionPredicate(
            this,
            ParameterUtils.validate("in", "values", values),
            true,
            true
        )

    override fun `in`(subQuery: TypedSubQuery<T>): Predicate =
        InSubQueryPredicate(
            this,
            ParameterUtils.validate("in", "subQuery", subQuery),
            false
        )

    override fun notIn(subQuery: TypedSubQuery<T>): Predicate =
        InSubQueryPredicate(
            this,
            ParameterUtils.validate("notIn", "subQuery", subQuery),
            true
        )

    override fun count(): NumericExpression<Long> =
        count(false)

    override fun count(distinct: Boolean): NumericExpression<Long> =
        if (distinct) {
            AggregationExpression.CountDistinct(this)
        } else {
            AggregationExpression.Count(this)
        }

    override fun coalesce(defaultValue: T): Expression<T> =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesce(defaultExpr: Expression<T>): Expression<T> =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesceBuilder(): CoalesceBuilder<T> =
        CoalesceBuilder(this)

    override fun asc(): Order =
        Order(this, OrderMode.ASC, NullOrderMode.UNSPECIFIED)

    override fun desc(): Order =
        Order(this, OrderMode.DESC, NullOrderMode.UNSPECIFIED)
}
