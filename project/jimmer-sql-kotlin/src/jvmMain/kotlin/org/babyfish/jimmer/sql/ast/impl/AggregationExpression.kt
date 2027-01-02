package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.math.BigDecimal
import java.util.Objects

abstract class AggregationExpression<T>(
    @JvmField var expression: Expression<*>
) : AbstractExpression<T>() {

    protected abstract fun functionName(): String

    protected open fun prefix(): String? = null

    override fun accept(visitor: AstVisitor) {
        visitor.visitAggregation(functionName(), expression, prefix())
    }

    final override fun renderTo(builder: AbstractSqlBuilder<*>) {
        validate(builder.sqlClient())

        builder.sql(functionName())
        builder.sql("(")
        val prefix = prefix()
        if (prefix != null) {
            builder.sql(prefix)
            builder.sql(" ")
        }
        renderExpression(builder)
        builder.sql(")")
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        return this
    }

    private fun validate(sqlClient: JSqlClientImplementor) {
        if (!sqlClient.dialect.isTupleCountSupported) {
            if (expression is PropExpression<*>) {
                val propExpr = expression as PropExpressionImpl<*>
                val partial = propExpr.getPartial(sqlClient.metadataStrategy)
                if (partial != null && partial.size() > 1) {
                    throw IllegalArgumentException(
                        "The `count` function does not support embedded property " +
                            "because multiple columns `count` is not supported by current dialect \"" +
                            sqlClient.dialect.javaClass.name +
                            "\""
                    )
                }
            } else if (expression is TupleExpressionImplementor<*>) {
                throw IllegalArgumentException(
                    "The `count` function does not support tuple expression " +
                        "because multiple columns `count` is not supported by current dialect \"" +
                        sqlClient.dialect.javaClass.name +
                        "\""
                )
            }
        }
    }

    protected open fun renderExpression(builder: AbstractSqlBuilder<*>) {
        renderChild(expression as Ast, builder)
    }

    override fun precedence(): Int = 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as AggregationExpression<*>
        return expression == other.expression
    }

    override fun hashCode(): Int =
        Objects.hash(expression)

    open class Count(expression: Expression<*>) : AggregationExpression<Long>(expression), NumericExpressionImplementor<Long> {

        override fun functionName(): String = "count"

        override val type: Class<Long>
            get() = Long::class.javaObjectType
    }

    class CountDistinct(expression: Expression<*>) : Count(expression) {

        override fun prefix(): String = "distinct"

        override fun renderExpression(builder: AbstractSqlBuilder<*>) {
            if (builder.sqlClient().dialect.isTupleCountSupported) {
                if (expression is PropExpressionImplementor<*>) {
                    (expression as PropExpressionImplementor<*>).renderTo(builder, true)
                    return
                }
                if (expression is TupleExpressionImplementor<*>) {
                    (expression as TupleExpressionImplementor<*>).renderTo(builder, true)
                    return
                }
            }
            super.renderExpression(builder)
        }
    }

    class Sum<N>(expression: Expression<*>) : AggregationExpression<N>(expression), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N> {

        override fun functionName(): String = "sum"

        @Suppress("UNCHECKED_CAST")
        override val type: Class<N>
            get() = (expression as AbstractExpression<*>).type as Class<N>
    }

    class SumAsLong(expression: Expression<*>) : AggregationExpression<Long>(expression), NumericExpressionImplementor<Long> {

        override fun functionName(): String = "sum"

        override val type: Class<Long>
            get() = Long::class.javaObjectType
    }

    open class Min<T : Comparable<*>>(expression: Expression<*>) : AggregationExpression<T>(expression), ComparableExpressionImplementor<T> {

        override fun functionName(): String = "min"

        @Suppress("UNCHECKED_CAST")
        override val type: Class<T>
            get() = (expression as AbstractExpression<*>).type as Class<T>
    }

    open class Max<T : Comparable<*>>(expression: Expression<*>) : AggregationExpression<T>(expression), ComparableExpressionImplementor<T> {

        override fun functionName(): String = "max"

        @Suppress("UNCHECKED_CAST")
        override val type: Class<T>
            get() = (expression as AbstractExpression<*>).type as Class<T>
    }

    class MinNumber<N>(expression: Expression<*>) : Min<N>(expression), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    class MaxNumber<N>(expression: Expression<*>) : Max<N>(expression), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    class Avg(expression: Expression<out Number>) : AggregationExpression<Double>(expression), NumericExpressionImplementor<Double> {

        override fun functionName(): String = "avg"

        override val type: Class<Double>
            get() = Double::class.javaObjectType
    }

    class AvgAsDecimal(expression: Expression<out Number>) : AggregationExpression<BigDecimal>(expression), NumericExpressionImplementor<BigDecimal> {

        override fun functionName(): String = "avg"

        override val type: Class<BigDecimal>
            get() = BigDecimal::class.java
    }
}
