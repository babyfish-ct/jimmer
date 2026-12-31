package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import java.util.ArrayList
import java.util.Objects

open class CaseBuilder<T>(
    private val type: Class<T>
) {

    private val whens: MutableList<Tuple2<Predicate, Expression<T>>> = ArrayList()

    @OldChain
    open fun `when`(cond: Predicate, then: T): CaseBuilder<T> =
        `when`(cond, Literals.any<T>(then))

    @OldChain
    open fun `when`(cond: Predicate, then: Expression<T>): CaseBuilder<T> {
        whens.add(Tuple2(cond, then))
        return this
    }

    open fun otherwiseNull(): Expression<T> =
        otherwise(null as Expression<T>?)

    open fun otherwise(otherwise: T): Expression<T> =
        otherwise(Literals.any<T>(otherwise))

    @Suppress("UNCHECKED_CAST")
    open fun otherwise(otherwise: Expression<T>?): Expression<T> {
        val whens = ArrayList(this.whens)
        if (String::class.java.isAssignableFrom(type)) {
            return StrExpr(
                whens as List<Tuple2<Predicate, Expression<String>>>,
                otherwise as Expression<String>?
            ) as Expression<T>
        }
        if (type.isPrimitive || Number::class.java.isAssignableFrom(type)) {
            return NumExpr<Int>(
                type as Class<Int>,
                whens as List<Tuple2<Predicate, Expression<Int>>>,
                otherwise as Expression<Int>?
            ) as Expression<T>
        }
        if (Comparable::class.java.isAssignableFrom(type)) {
            return CmpExpr<String>(
                type as Class<String>,
                whens as List<Tuple2<Predicate, Expression<String>>>,
                otherwise as Expression<String>?
            ) as Expression<T>
        }
        return AnyExpr(type, whens, otherwise)
    }

    open class Str constructor() : CaseBuilder<String>(String::class.java) {

        override fun `when`(cond: Predicate, then: String): Str =
            super.`when`(cond, then) as Str

        override fun `when`(cond: Predicate, then: Expression<String>): Str =
            super.`when`(cond, then) as Str

        override fun otherwiseNull(): StringExpression =
            super.otherwiseNull() as StringExpression

        override fun otherwise(otherwise: String): StringExpression =
            super.otherwise(otherwise) as StringExpression

        override fun otherwise(otherwise: Expression<String>?): StringExpression =
            super.otherwise(otherwise) as StringExpression
    }

    open class Num<N> constructor(type: Class<N>) : CaseBuilder<N>(type)
        where N : Number, N : Comparable<N> {

        override fun `when`(cond: Predicate, then: N): Num<N> =
            super.`when`(cond, then) as Num<N>

        override fun `when`(cond: Predicate, then: Expression<N>): Num<N> =
            super.`when`(cond, then) as Num<N>

        override fun otherwiseNull(): NumericExpression<N> =
            super.otherwiseNull() as NumericExpression<N>

        override fun otherwise(otherwise: N): NumericExpression<N> =
            super.otherwise(otherwise) as NumericExpression<N>

        override fun otherwise(otherwise: Expression<N>?): NumericExpression<N> =
            super.otherwise(otherwise) as NumericExpression<N>
    }

    open class Cmp<T : Comparable<*>> constructor(type: Class<T>) : CaseBuilder<T>(type) {

        override fun `when`(cond: Predicate, then: T): Cmp<T> =
            super.`when`(cond, then) as Cmp<T>

        override fun `when`(cond: Predicate, then: Expression<T>): Cmp<T> =
            super.`when`(cond, then) as Cmp<T>

        override fun otherwiseNull(): ComparableExpression<T> =
            super.otherwiseNull() as ComparableExpression<T>

        override fun otherwise(otherwise: T): ComparableExpression<T> =
            super.otherwise(otherwise) as ComparableExpression<T>

        override fun otherwise(otherwise: Expression<T>?): ComparableExpression<T> =
            super.otherwise(otherwise) as ComparableExpression<T>
    }

    private open class AnyExpr<T>(
        override val type: Class<T>,
        private var whens: List<Tuple2<Predicate, Expression<T>>>,
        private var otherwise: Expression<T>?
    ) : AbstractExpression<T>() {

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            for (whenItem in whens) {
                (whenItem._1 as Ast).accept(visitor)
                (whenItem._2 as Ast).accept(visitor)
            }
            otherwise?.let { (it as Ast).accept(visitor) }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            usingLowestPrecedence {
                builder.sql("case")
                for (whenItem in whens) {
                    builder.sql(" when ")
                    renderChild(whenItem._1 as Ast, builder)
                    builder.sql(" then ")
                    renderChild(whenItem._2 as Ast, builder)
                }
                val o = otherwise
                if (o != null) {
                    builder.sql(" else ")
                    renderChild(o as Ast, builder)
                }
                builder.sql(" end")
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            whens.any { hasVirtualPredicate(it._1) || hasVirtualPredicate(it._2) } ||
                hasVirtualPredicate(otherwise)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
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
                whens == other.whens &&
                Objects.equals(otherwise, other.otherwise)
        }

        override fun hashCode(): Int =
            Objects.hash(type, whens, otherwise)
    }

    private class StrExpr(
        whens: List<Tuple2<Predicate, Expression<String>>>,
        otherwise: Expression<String>?
    ) : AnyExpr<String>(String::class.java, whens, otherwise), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    private class NumExpr<N>(
        type: Class<N>,
        whens: List<Tuple2<Predicate, Expression<N>>>,
        otherwise: Expression<N>?
    ) : AnyExpr<N>(type, whens, otherwise), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class CmpExpr<T : Comparable<*>>(
        type: Class<T>,
        whens: List<Tuple2<Predicate, Expression<T>>>,
        otherwise: Expression<T>?
    ) : AnyExpr<T>(type, whens, otherwise), ComparableExpressionImplementor<T>
}
