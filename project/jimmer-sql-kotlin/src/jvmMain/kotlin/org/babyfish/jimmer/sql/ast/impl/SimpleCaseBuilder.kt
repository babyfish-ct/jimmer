package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import java.util.ArrayList
import java.util.Objects

open class SimpleCaseBuilder<C, T> internal constructor(
    private val type: Class<T>,
    private val expression: Expression<*>
) {

    private val whens: MutableList<Tuple2<Expression<*>, Expression<T>>> = ArrayList()

    open fun `when`(cond: C, then: T): SimpleCaseBuilder<C, T> {
        val condition: Expression<C> = Literals.any(cond)
        val value: Expression<T> = Literals.any(then)
        return `when`(condition, value)
    }

    open fun `when`(cond: Expression<C>, then: T): SimpleCaseBuilder<C, T> {
        val value: Expression<T> = Literals.any(then)
        return `when`(cond, value)
    }

    open fun `when`(cond: C, then: Expression<T>): SimpleCaseBuilder<C, T> {
        val condition: Expression<C> = Literals.any(cond)
        return `when`(condition, then)
    }

    open fun `when`(cond: Expression<C>, then: Expression<T>): SimpleCaseBuilder<C, T> {
        whens.add(Tuple2(cond, then))
        return this
    }

    open fun otherwise(otherwise: T): Expression<T> =
        otherwise(Literals.any(otherwise))

    @Suppress("UNCHECKED_CAST")
    open fun otherwise(otherwise: Expression<T>): Expression<T> {
        val whens = ArrayList(this.whens)
        if (String::class.java.isAssignableFrom(type)) {
            return StrExpr(
                expression,
                whens as List<Tuple2<Expression<*>, Expression<String>>>,
                otherwise as Expression<String>
            ) as Expression<T>
        }
        if (type.isPrimitive || Number::class.java.isAssignableFrom(type)) {
            return NumExpr<Int>(
                type as Class<Int>,
                expression,
                whens as List<Tuple2<Expression<*>, Expression<Int>>>,
                otherwise as Expression<Int>
            ) as Expression<T>
        }
        if (Comparable::class.java.isAssignableFrom(type)) {
            return CmpExpr<String>(
                type as Class<String>,
                expression,
                whens as List<Tuple2<Expression<*>, Expression<String>>>,
                otherwise as Expression<String>
            ) as Expression<T>
        }
        return AnyExpr(type, expression, whens, otherwise)
    }

    open class Str<C> internal constructor(
        expression: Expression<*>
    ) : SimpleCaseBuilder<C, String>(String::class.java, expression) {

        override fun `when`(cond: C, then: String): Str<C> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: String): Str<C> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: C, then: Expression<String>): Str<C> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: Expression<String>): Str<C> {
            super.`when`(cond, then)
            return this
        }

        override fun otherwise(otherwise: String): StringExpression =
            super.otherwise(otherwise) as StringExpression

        override fun otherwise(otherwise: Expression<String>): StringExpression =
            super.otherwise(otherwise) as StringExpression
    }

    open class Num<C, N> internal constructor(
        type: Class<N>,
        expression: Expression<*>
    ) : SimpleCaseBuilder<C, N>(type, expression)
        where N : Number, N : Comparable<N> {

        override fun `when`(cond: C, then: N): Num<C, N> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: N): Num<C, N> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: C, then: Expression<N>): Num<C, N> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: Expression<N>): Num<C, N> {
            super.`when`(cond, then)
            return this
        }

        override fun otherwise(otherwise: N): NumericExpression<N> =
            super.otherwise(otherwise) as NumericExpression<N>

        override fun otherwise(otherwise: Expression<N>): NumericExpression<N> =
            super.otherwise(otherwise) as NumericExpression<N>
    }

    open class Cmp<C, T : Comparable<*>> internal constructor(
        type: Class<T>,
        expression: Expression<*>
    ) : SimpleCaseBuilder<C, T>(type, expression) {

        override fun `when`(cond: C, then: T): Cmp<C, T> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: T): Cmp<C, T> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: C, then: Expression<T>): Cmp<C, T> {
            super.`when`(cond, then)
            return this
        }

        override fun `when`(cond: Expression<C>, then: Expression<T>): Cmp<C, T> {
            super.`when`(cond, then)
            return this
        }

        override fun otherwise(otherwise: T): ComparableExpression<T> =
            super.otherwise(otherwise) as ComparableExpression<T>

        override fun otherwise(otherwise: Expression<T>): ComparableExpression<T> =
            super.otherwise(otherwise) as ComparableExpression<T>
    }

    private open class AnyExpr<T>(
        override val type: Class<T>,
        private var expression: Expression<*>,
        private var whens: List<Tuple2<Expression<*>, Expression<T>>>,
        private var otherwise: Expression<T>
    ) : AbstractExpression<T>() {

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expression as Ast).accept(visitor)
            for (whenItem in whens) {
                (whenItem._1 as Ast).accept(visitor)
                (whenItem._2 as Ast).accept(visitor)
            }
            (otherwise as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            usingLowestPrecedence {
                builder.sql("case ")
                renderChild(expression as Ast, builder)
                for (whenItem in whens) {
                    builder.sql(" when ")
                    renderChild(whenItem._1 as Ast, builder)
                    builder.sql(" then ")
                    renderChild(whenItem._2 as Ast, builder)
                }
                builder.sql(" else ")
                renderChild(otherwise as Ast, builder)
                builder.sql(" end")
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expression) ||
                whens.any { hasVirtualPredicate(it._1) || hasVirtualPredicate(it._2) } ||
                hasVirtualPredicate(otherwise)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
            expression = ctx.resolveVirtualPredicate(expression)
            whens = whens.map {
                Tuple2(
                    ctx.resolveVirtualPredicate(it._1),
                    ctx.resolveVirtualPredicate(it._2)
                )
            }
            otherwise = ctx.resolveVirtualPredicate(otherwise)
            return this
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as AnyExpr<*>
            return type == other.type &&
                expression == other.expression &&
                whens == other.whens &&
                otherwise == other.otherwise
        }

        override fun hashCode(): Int =
            Objects.hash(type, expression, whens, otherwise)
    }

    private class StrExpr(
        expression: Expression<*>,
        whens: List<Tuple2<Expression<*>, Expression<String>>>,
        otherwise: Expression<String>
    ) : AnyExpr<String>(String::class.java, expression, whens, otherwise),
        StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    private class NumExpr<N>(
        type: Class<N>,
        expression: Expression<*>,
        whens: List<Tuple2<Expression<*>, Expression<N>>>,
        otherwise: Expression<N>
    ) : AnyExpr<N>(type, expression, whens, otherwise),
        NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class CmpExpr<T : Comparable<*>>(
        type: Class<T>,
        expression: Expression<*>,
        whens: List<Tuple2<Expression<*>, Expression<T>>>,
        otherwise: Expression<T>
    ) : AnyExpr<T>(type, expression, whens, otherwise),
        ComparableExpressionImplementor<T>
}
