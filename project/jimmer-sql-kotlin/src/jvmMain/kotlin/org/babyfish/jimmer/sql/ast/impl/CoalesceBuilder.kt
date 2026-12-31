package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.time.temporal.Temporal
import java.util.ArrayList
import java.util.Date
import java.util.Objects

open class CoalesceBuilder<T>(
    expression: Expression<T>
) {

    private var expressions: MutableList<Expression<T>> = ArrayList<Expression<T>>().also {
        it.add(expression)
    }

    open fun or(expr: Expression<T>): CoalesceBuilder<T> {
        if (!Classes.matches(
                (expressions[0] as ExpressionImplementor<*>).type,
                (expr as ExpressionImplementor<*>).type
            )
        ) {
            throw IllegalArgumentException("The branches of coalesce must belong to same type")
        }
        expressions.add(expr)
        return this
    }

    @Suppress("UNCHECKED_CAST")
    open fun or(value: T?): CoalesceBuilder<T> =
        or(Literals.any<T?>(value) as Expression<T>)

    @Suppress("UNCHECKED_CAST")
    open fun build(): Expression<T> {
        val clonedList: MutableList<Expression<*>>
        val first = expressions[0]
        if (first is Expr<*>) {
            clonedList = ArrayList(first.expressions)
            clonedList.addAll(expressions.subList(1, expressions.size))
        } else {
            clonedList = ArrayList(expressions)
        }
        val javaClass = (expressions[0] as ExpressionImplementor<*>).type
        if (String::class.java == javaClass) {
            return StrExpr(clonedList) as Expression<T>
        }
        if (javaClass.isPrimitive || Number::class.java.isAssignableFrom(javaClass)) {
            return NumExpr<Int>(clonedList) as Expression<T>
        }
        if (Temporal::class.java.isAssignableFrom(javaClass)) {
            return TpExpr<java.time.LocalDate>(clonedList) as Expression<T>
        }
        if (Date::class.java.isAssignableFrom(javaClass)) {
            return DtExpr<Date>(clonedList) as Expression<T>
        }
        if (Comparable::class.java.isAssignableFrom(javaClass)) {
            return CmpExpr<String>(clonedList) as Expression<T>
        }
        return Expr(clonedList)
    }

    open class Str constructor(expression: Expression<String>) : Cmp<String>(expression) {

        override fun or(expr: Expression<String>): Str =
            super.or(expr) as Str

        override fun or(value: String?): Str =
            super.or(value) as Str

        override fun build(): StringExpression =
            super.build() as StringExpression
    }

    open class Num<N> constructor(expression: Expression<N>) : Cmp<N>(expression)
        where N : Number, N : Comparable<N> {

        override fun or(expr: Expression<N>): Num<N> =
            super.or(expr) as Num<N>

        override fun or(value: N?): Num<N> =
            super.or(value) as Num<N>

        override fun build(): NumericExpression<N> =
            super.build() as NumericExpression<N>
    }

    open class Dt<T> constructor(expression: Expression<T>) : Cmp<T>(expression)
        where T : Date, T : Comparable<Date> {

        override fun or(expr: Expression<T>): Dt<T> =
            super.or(expr) as Dt<T>

        override fun or(value: T?): Dt<T> =
            super.or(value) as Dt<T>

        override fun build(): DateExpression<T> =
            super.build() as DateExpression<T>
    }

    open class Tp<T> constructor(expression: Expression<T>) : Cmp<T>(expression)
        where T : Temporal, T : Comparable<*> {

        override fun or(expr: Expression<T>): Tp<T> =
            super.or(expr) as Tp<T>

        override fun or(value: T?): Tp<T> =
            super.or(value) as Tp<T>

        override fun build(): TemporalExpression<T> =
            super.build() as TemporalExpression<T>
    }

    open class Cmp<T : Comparable<*>> constructor(expression: Expression<T>) : CoalesceBuilder<T>(expression) {

        override fun or(expr: Expression<T>): Cmp<T> =
            super.or(expr) as Cmp<T>

        override fun or(value: T?): Cmp<T> =
            super.or(value) as Cmp<T>

        override fun build(): ComparableExpression<T> =
            super.build() as ComparableExpression<T>
    }

    private open class Expr<T>(
        var expressions: MutableList<Expression<*>>
    ) : AbstractExpression<T>() {

        @Suppress("UNCHECKED_CAST")
        override val type: Class<T>
            get() = (expressions[0] as ExpressionImplementor<T>).type

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            for (expression in expressions) {
                (expression as Ast).accept(visitor)
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            if (expressions.size == 1) {
                renderChild(expressions[0] as Ast, builder)
            } else {
                builder.sql("coalesce").enter(AbstractSqlBuilder.ScopeType.LIST)
                for (expression in expressions) {
                    builder.separator()
                    renderChild(expression as Ast, builder)
                }
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expressions)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
            expressions = ctx.resolveVirtualPredicates(expressions).toMutableList()
            return this
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr<*>
            return expressions == other.expressions
        }

        override fun hashCode(): Int =
            Objects.hash(expressions)
    }

    private class StrExpr(expressions: MutableList<Expression<*>>) : Expr<String>(expressions), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    private class NumExpr<N>(expressions: MutableList<Expression<*>>) : Expr<N>(expressions), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class TpExpr<T>(expressions: MutableList<Expression<*>>) : Expr<T>(expressions), TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    private class DtExpr<T>(expressions: MutableList<Expression<*>>) : Expr<T>(expressions), DateExpressionImplementor<T>
        where T : Date, T : Comparable<Date>

    private class CmpExpr<T : Comparable<*>>(expressions: MutableList<Expression<*>>) : Expr<T>(expressions), ComparableExpressionImplementor<T>
}
