package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NativeComparable
import org.babyfish.jimmer.sql.ast.NativeDateExpression
import org.babyfish.jimmer.sql.ast.NativeExpression
import org.babyfish.jimmer.sql.ast.NativeNumeric
import org.babyfish.jimmer.sql.ast.NativeString
import org.babyfish.jimmer.sql.ast.NativeTemporalExpression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.expr.CoalesceExpression
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.compat.PlatformTemporal

open class CoalesceBuilder<T>(
    expression: Expression<T>
) {
    protected val expressions: MutableList<Expression<T>> = mutableListOf(expression)

    open fun or(expr: Expression<T>): CoalesceBuilder<T> {
        expressions += expr
        return this
    }

    open fun or(value: T?): CoalesceBuilder<T> =
        or(NativeExpression(ConstantExpression(value)))

    open fun build(): Expression<T> =
        NativeExpression(CoalesceExpression(expressions.map { it.expressionNode() }))

    open class Str(expression: Expression<String>) : Cmp<String>(expression) {
        override fun or(expr: Expression<String>): Str = apply { super.or(expr) }
        override fun or(value: String?): Str = apply { super.or(value) }
        override fun build(): StringExpression =
            NativeString(CoalesceExpression(expressions.map { it.expressionNode() }))
    }

    open class Num<N>(expression: Expression<N>) : Cmp<N>(expression)
        where N : Number, N : Comparable<N> {
        override fun or(expr: Expression<N>): Num<N> = apply { super.or(expr) }
        override fun or(value: N?): Num<N> = apply { super.or(value) }
        override fun build(): NumericExpression<N> =
            NativeNumeric(CoalesceExpression(expressions.map { it.expressionNode() }))
    }

    open class Cmp<T : Comparable<*>>(expression: Expression<T>) : CoalesceBuilder<T>(expression) {
        override fun or(expr: Expression<T>): Cmp<T> = apply { super.or(expr) }
        override fun or(value: T?): Cmp<T> = apply { super.or(value) }
        override fun build(): ComparableExpression<T> =
            NativeComparable(CoalesceExpression(expressions.map { it.expressionNode() }))
    }

    open class Dt<T>(
        expression: Expression<T>
    ) : Cmp<T>(expression) where T : PlatformDate {
        override fun or(expr: Expression<T>): Dt<T> = apply { super.or(expr) }
        override fun or(value: T?): Dt<T> = apply { super.or(value) }
        override fun build(): DateExpression<T> =
            NativeDateExpression(CoalesceExpression(expressions.map { it.expressionNode() }))
    }

    open class Tp<T>(
        expression: Expression<T>
    ) : Cmp<T>(expression) where T : PlatformTemporal, T : Comparable<T> {
        override fun or(expr: Expression<T>): Tp<T> = apply { super.or(expr) }
        override fun or(value: T?): Tp<T> = apply { super.or(value) }
        override fun build(): TemporalExpression<T> =
            NativeTemporalExpression(CoalesceExpression(expressions.map { it.expressionNode() }))
    }
}
