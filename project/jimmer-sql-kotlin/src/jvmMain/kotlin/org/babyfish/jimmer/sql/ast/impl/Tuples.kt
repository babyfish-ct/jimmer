package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import java.util.Objects

object Tuples {

    class Expr2<T1, T2> (
        expr1: Selection<T1>?,
        expr2: Selection<T2>?
    ) : AbstractExpression<Tuple2<T1, T2>>(), TupleExpressionImplementor<Tuple2<T1, T2>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple2<T1, T2>>
            get() = Tuple2::class.java as Class<Tuple2<T1, T2>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr2(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2)
            )

        override fun size(): Int = 2

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr2<*, *>
            return expr1 == other.expr1 && expr2 == other.expr2
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2)
    }

    class Expr3<T1, T2, T3>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?
    ) : AbstractExpression<Tuple3<T1, T2, T3>>(), TupleExpressionImplementor<Tuple3<T1, T2, T3>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple3<T1, T2, T3>>
            get() = Tuple3::class.java as Class<Tuple3<T1, T2, T3>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr3(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3)
            )

        override fun size(): Int = 3

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr3<*, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3)
    }

    class Expr4<T1, T2, T3, T4>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?
    ) : AbstractExpression<Tuple4<T1, T2, T3, T4>>(), TupleExpressionImplementor<Tuple4<T1, T2, T3, T4>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple4<T1, T2, T3, T4>>
            get() = Tuple4::class.java as Class<Tuple4<T1, T2, T3, T4>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr4(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4)
            )

        override fun size(): Int = 4

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr4<*, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4)
    }

    class Expr5<T1, T2, T3, T4, T5>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?,
        expr5: Selection<T5>?
    ) : AbstractExpression<Tuple5<T1, T2, T3, T4, T5>>(), TupleExpressionImplementor<Tuple5<T1, T2, T3, T4, T5>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        private val expr5: Selection<T5> = Objects.requireNonNull(expr5, "expr5 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple5<T1, T2, T3, T4, T5>>
            get() = Tuple5::class.java as Class<Tuple5<T1, T2, T3, T4, T5>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
            (expr5 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            builder.sql(", ")
            renderChild(expr5 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4) ||
                hasVirtualPredicate(expr5)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr5(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4),
                ctx.resolveVirtualPredicate(expr5)
            )

        override fun size(): Int = 5

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                4 -> expr5
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr5<*, *, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4 &&
                expr5 == other.expr5
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4, expr5)
    }

    class Expr6<T1, T2, T3, T4, T5, T6>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?,
        expr5: Selection<T5>?,
        expr6: Selection<T6>?
    ) : AbstractExpression<Tuple6<T1, T2, T3, T4, T5, T6>>(),
        TupleExpressionImplementor<Tuple6<T1, T2, T3, T4, T5, T6>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        private val expr5: Selection<T5> = Objects.requireNonNull(expr5, "expr5 cannot be null")!!

        private val expr6: Selection<T6> = Objects.requireNonNull(expr6, "expr6 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple6<T1, T2, T3, T4, T5, T6>>
            get() = Tuple6::class.java as Class<Tuple6<T1, T2, T3, T4, T5, T6>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
            (expr5 as Ast).accept(visitor)
            (expr6 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            builder.sql(", ")
            renderChild(expr5 as Ast, builder)
            builder.sql(", ")
            renderChild(expr6 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4) ||
                hasVirtualPredicate(expr5) ||
                hasVirtualPredicate(expr6)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr6(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4),
                ctx.resolveVirtualPredicate(expr5),
                ctx.resolveVirtualPredicate(expr6)
            )

        override fun size(): Int = 6

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                4 -> expr5
                5 -> expr6
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr6<*, *, *, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4 &&
                expr5 == other.expr5 &&
                expr6 == other.expr6
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4, expr5, expr6)
    }

    class Expr7<T1, T2, T3, T4, T5, T6, T7>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?,
        expr5: Selection<T5>?,
        expr6: Selection<T6>?,
        expr7: Selection<T7>?
    ) : AbstractExpression<Tuple7<T1, T2, T3, T4, T5, T6, T7>>(),
        TupleExpressionImplementor<Tuple7<T1, T2, T3, T4, T5, T6, T7>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        private val expr5: Selection<T5> = Objects.requireNonNull(expr5, "expr5 cannot be null")!!

        private val expr6: Selection<T6> = Objects.requireNonNull(expr6, "expr6 cannot be null")!!

        private val expr7: Selection<T7> = Objects.requireNonNull(expr7, "expr7 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple7<T1, T2, T3, T4, T5, T6, T7>>
            get() = Tuple7::class.java as Class<Tuple7<T1, T2, T3, T4, T5, T6, T7>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
            (expr5 as Ast).accept(visitor)
            (expr6 as Ast).accept(visitor)
            (expr7 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            builder.sql(", ")
            renderChild(expr5 as Ast, builder)
            builder.sql(", ")
            renderChild(expr6 as Ast, builder)
            builder.sql(", ")
            renderChild(expr7 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4) ||
                hasVirtualPredicate(expr5) ||
                hasVirtualPredicate(expr6) ||
                hasVirtualPredicate(expr7)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr7(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4),
                ctx.resolveVirtualPredicate(expr5),
                ctx.resolveVirtualPredicate(expr6),
                ctx.resolveVirtualPredicate(expr7)
            )

        override fun size(): Int = 7

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                4 -> expr5
                5 -> expr6
                6 -> expr7
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr7<*, *, *, *, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4 &&
                expr5 == other.expr5 &&
                expr6 == other.expr6 &&
                expr7 == other.expr7
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4, expr5, expr6, expr7)
    }

    class Expr8<T1, T2, T3, T4, T5, T6, T7, T8>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?,
        expr5: Selection<T5>?,
        expr6: Selection<T6>?,
        expr7: Selection<T7>?,
        expr8: Selection<T8>?
    ) : AbstractExpression<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(),
        TupleExpressionImplementor<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        private val expr5: Selection<T5> = Objects.requireNonNull(expr5, "expr5 cannot be null")!!

        private val expr6: Selection<T6> = Objects.requireNonNull(expr6, "expr6 cannot be null")!!

        private val expr7: Selection<T7> = Objects.requireNonNull(expr7, "expr7 cannot be null")!!

        private val expr8: Selection<T8> = Objects.requireNonNull(expr8, "expr8 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>
            get() = Tuple8::class.java as Class<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
            (expr5 as Ast).accept(visitor)
            (expr6 as Ast).accept(visitor)
            (expr7 as Ast).accept(visitor)
            (expr8 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            builder.sql(", ")
            renderChild(expr5 as Ast, builder)
            builder.sql(", ")
            renderChild(expr6 as Ast, builder)
            builder.sql(", ")
            renderChild(expr7 as Ast, builder)
            builder.sql(", ")
            renderChild(expr8 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4) ||
                hasVirtualPredicate(expr5) ||
                hasVirtualPredicate(expr6) ||
                hasVirtualPredicate(expr7) ||
                hasVirtualPredicate(expr8)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr8(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4),
                ctx.resolveVirtualPredicate(expr5),
                ctx.resolveVirtualPredicate(expr6),
                ctx.resolveVirtualPredicate(expr7),
                ctx.resolveVirtualPredicate(expr8)
            )

        override fun size(): Int = 8

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                4 -> expr5
                5 -> expr6
                6 -> expr7
                7 -> expr8
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr8<*, *, *, *, *, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4 &&
                expr5 == other.expr5 &&
                expr6 == other.expr6 &&
                expr7 == other.expr7 &&
                expr8 == other.expr8
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4, expr5, expr6, expr7, expr8)
    }

    class Expr9<T1, T2, T3, T4, T5, T6, T7, T8, T9>(
        expr1: Selection<T1>?,
        expr2: Selection<T2>?,
        expr3: Selection<T3>?,
        expr4: Selection<T4>?,
        expr5: Selection<T5>?,
        expr6: Selection<T6>?,
        expr7: Selection<T7>?,
        expr8: Selection<T8>?,
        expr9: Selection<T9>?
    ) : AbstractExpression<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(),
        TupleExpressionImplementor<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> {

        private val expr1: Selection<T1> = Objects.requireNonNull(expr1, "expr1 cannot be null")!!

        private val expr2: Selection<T2> = Objects.requireNonNull(expr2, "expr2 cannot be null")!!

        private val expr3: Selection<T3> = Objects.requireNonNull(expr3, "expr3 cannot be null")!!

        private val expr4: Selection<T4> = Objects.requireNonNull(expr4, "expr4 cannot be null")!!

        private val expr5: Selection<T5> = Objects.requireNonNull(expr5, "expr5 cannot be null")!!

        private val expr6: Selection<T6> = Objects.requireNonNull(expr6, "expr6 cannot be null")!!

        private val expr7: Selection<T7> = Objects.requireNonNull(expr7, "expr7 cannot be null")!!

        private val expr8: Selection<T8> = Objects.requireNonNull(expr8, "expr8 cannot be null")!!

        private val expr9: Selection<T9> = Objects.requireNonNull(expr9, "expr9 cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>
            get() = Tuple9::class.java as Class<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            (expr1 as Ast).accept(visitor)
            (expr2 as Ast).accept(visitor)
            (expr3 as Ast).accept(visitor)
            (expr4 as Ast).accept(visitor)
            (expr5 as Ast).accept(visitor)
            (expr6 as Ast).accept(visitor)
            (expr7 as Ast).accept(visitor)
            (expr8 as Ast).accept(visitor)
            (expr9 as Ast).accept(visitor)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            renderChild(expr1 as Ast, builder)
            builder.sql(", ")
            renderChild(expr2 as Ast, builder)
            builder.sql(", ")
            renderChild(expr3 as Ast, builder)
            builder.sql(", ")
            renderChild(expr4 as Ast, builder)
            builder.sql(", ")
            renderChild(expr5 as Ast, builder)
            builder.sql(", ")
            renderChild(expr6 as Ast, builder)
            builder.sql(", ")
            renderChild(expr7 as Ast, builder)
            builder.sql(", ")
            renderChild(expr8 as Ast, builder)
            builder.sql(", ")
            renderChild(expr9 as Ast, builder)
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(expr1) ||
                hasVirtualPredicate(expr2) ||
                hasVirtualPredicate(expr3) ||
                hasVirtualPredicate(expr4) ||
                hasVirtualPredicate(expr5) ||
                hasVirtualPredicate(expr6) ||
                hasVirtualPredicate(expr7) ||
                hasVirtualPredicate(expr8) ||
                hasVirtualPredicate(expr9)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            Expr9(
                ctx.resolveVirtualPredicate(expr1),
                ctx.resolveVirtualPredicate(expr2),
                ctx.resolveVirtualPredicate(expr3),
                ctx.resolveVirtualPredicate(expr4),
                ctx.resolveVirtualPredicate(expr5),
                ctx.resolveVirtualPredicate(expr6),
                ctx.resolveVirtualPredicate(expr7),
                ctx.resolveVirtualPredicate(expr8),
                ctx.resolveVirtualPredicate(expr9)
            )

        override fun size(): Int = 9

        override operator fun get(index: Int): Selection<*> =
            when (index) {
                0 -> expr1
                1 -> expr2
                2 -> expr3
                3 -> expr4
                4 -> expr5
                5 -> expr6
                6 -> expr7
                7 -> expr8
                8 -> expr9
                else -> throw IllegalArgumentException(
                    "Index must between 0 and ${size() - 1}"
                )
            }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Expr9<*, *, *, *, *, *, *, *, *>
            return expr1 == other.expr1 &&
                expr2 == other.expr2 &&
                expr3 == other.expr3 &&
                expr4 == other.expr4 &&
                expr5 == other.expr5 &&
                expr6 == other.expr6 &&
                expr7 == other.expr7 &&
                expr8 == other.expr8 &&
                expr9 == other.expr9
        }

        override fun hashCode(): Int =
            Objects.hash(expr1, expr2, expr3, expr4, expr5, expr6, expr7, expr8, expr9)
    }
}
