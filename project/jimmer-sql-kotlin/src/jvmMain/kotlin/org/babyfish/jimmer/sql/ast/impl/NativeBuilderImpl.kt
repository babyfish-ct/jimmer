package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NativeBuilder
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.time.LocalDate
import java.time.temporal.Temporal
import java.util.ArrayList
import java.util.Date
import java.util.Objects

open class NativeBuilderImpl<T> internal constructor(
    type: Class<T>,
    private val sql: String
) : NativeBuilder<T> {

    @JvmField
    protected val type: Class<T> = type

    private val expressions = ArrayList<Expression<*>>()

    private val values = ArrayList<Expression<*>>()

    @OldChain
    override fun expression(expression: Expression<*>): NativeBuilder<T> {
        expressions.add(expression)
        return this
    }

    @OldChain
    override fun value(value: Any): NativeBuilder<T> {
        if (value is Expression<*>) {
            throw IllegalArgumentException(
                "value() cannot accept expression, please call expression()"
            )
        }
        values.add(Literals.any(value))
        return this
    }

    protected fun parts(): List<Any> =
        NativeBuilderImpl.parts(sql, expressions, values)

    override fun build(): Expression<T> =
        AnyExpression(type, parts())

    private class Str(
        sql: String
    ) : NativeBuilderImpl<String>(String::class.java, sql), NativeBuilder.Str {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder.Str {
            super.expression(expression)
            return this
        }

        @OldChain
        override fun value(value: Any): NativeBuilder.Str {
            super.value(value)
            return this
        }

        override fun build(): StringExpression =
            StrExpression(parts())
    }

    private open class Cmp<T : Comparable<*>>(
        type: Class<T>,
        sql: String
    ) : NativeBuilderImpl<T>(type, sql), NativeBuilder.Cmp<T> {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder.Cmp<T> {
            super.expression(expression)
            return this
        }

        @OldChain
        override fun value(value: Any): NativeBuilder.Cmp<T> {
            super.value(value)
            return this
        }

        override fun build(): ComparableExpression<T> =
            CmpExpression(type, parts())
    }

    private class Num<N>(
        type: Class<N>,
        sql: String
    ) : Cmp<N>(type, sql), NativeBuilder.Num<N>
        where N : Number, N : Comparable<N> {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder.Num<N> {
            super.expression(expression)
            return this
        }

        @OldChain
        override fun value(value: Any): NativeBuilder.Num<N> {
            super.value(value)
            return this
        }

        override fun build(): NumericExpression<N> =
            NumExpression(type, parts())
    }

    private class Dt<T>(
        type: Class<T>,
        sql: String
    ) : Cmp<T>(type, sql), NativeBuilder.Dt<T>
        where T : Date, T : Comparable<Date> {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder.Dt<T> {
            super.expression(expression)
            return this
        }

        @OldChain
        override fun value(value: Any): NativeBuilder.Dt<T> {
            super.value(value)
            return this
        }

        override fun build(): DateExpression<T> =
            DateExpression(type, parts())
    }

    private class Prd(
        sql: String
    ) : NativeBuilderImpl<Boolean>(Boolean::class.javaObjectType, sql), NativeBuilder.Prd {

        @OldChain
        override fun expression(expression: Expression<*>): NativeBuilder.Prd {
            super.expression(expression)
            return this
        }

        @OldChain
        override fun value(value: Any): NativeBuilder.Prd {
            super.value(value)
            return this
        }

        override fun build(): Predicate =
            PrdExpression(parts())
    }

    private open class AnyExpression<T> internal constructor(
        type: Class<T>,
        private var parts: List<Any>
    ) : AbstractExpression<T>() {

        override val type: Class<T> = type

        override fun precedence(): Int = 0

        override fun accept(visitor: AstVisitor) {
            for (part in parts) {
                if (part is Ast) {
                    part.accept(visitor)
                }
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            for (part in parts) {
                if (part is Ast) {
                    renderChild(part, builder)
                } else {
                    builder.sql(part as String)
                }
            }
        }

        override fun determineHasVirtualPredicate(): Boolean =
            hasVirtualPredicate(parts)

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
            parts = parts.map { part ->
                val newPart: Any? = ctx.resolveVirtualPredicate(part)
                if (part === newPart) {
                    part
                } else if (newPart == null) {
                    throw IllegalArgumentException(
                        "Native SQL Expression does not support virtual predicate"
                    )
                } else {
                    newPart
                }
            }
            return this
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as AnyExpression<*>
            return type == other.type && parts == other.parts
        }

        override fun hashCode(): Int =
            Objects.hash(type, parts)
    }

    private class StrExpression(
        parts: List<Any>
    ) : AnyExpression<String>(String::class.java, parts), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    private class NumExpression<N>(
        type: Class<N>,
        parts: List<Any>
    ) : AnyExpression<N>(type, parts), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class DateExpression<T>(
        type: Class<T>,
        parts: List<Any>
    ) : CmpExpression<T>(type, parts), DateExpressionImplementor<T>
        where T : Date, T : Comparable<Date>

    private class TemporalExpression<T>(
        type: Class<T>,
        parts: List<Any>
    ) : CmpExpression<T>(type, parts), TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    private open class CmpExpression<T : Comparable<*>>(
        type: Class<T>,
        parts: List<Any>
    ) : AnyExpression<T>(type, parts), ComparableExpressionImplementor<T>

    private class PrdExpression(
        parts: List<Any>
    ) : AnyExpression<Boolean>(Boolean::class.javaObjectType, parts), PredicateImplementor

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> any(type: Class<T>, sql: String): NativeBuilder<T> {
            if (String::class.java == type) {
                return Str(sql) as NativeBuilder<T>
            }
            if (Boolean::class.javaPrimitiveType == type || Boolean::class.javaObjectType == type) {
                return Prd(sql) as NativeBuilder<T>
            }
            if (Number::class.java.isAssignableFrom(type)) {
                return Num(type as Class<Int>, sql) as NativeBuilder<T>
            }
            if (Comparable::class.java.isAssignableFrom(type)) {
                return Cmp(type as Class<Comparable<*>>, sql) as NativeBuilder<T>
            }
            return NativeBuilderImpl(type, sql)
        }

        @JvmStatic
        fun string(sql: String): NativeBuilder.Str =
            Str(sql)

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : Comparable<*>> comparable(type: Class<T>, sql: String): NativeBuilder.Cmp<T> {
            if (Number::class.java.isAssignableFrom(type)) {
                return Num(type as Class<Int>, sql) as NativeBuilder.Cmp<T>
            }
            return Cmp(type, sql)
        }

        @JvmStatic
        fun <N> numeric(type: Class<N>, sql: String): NativeBuilder.Num<N>
            where N : Number, N : Comparable<N> =
            Num(type, sql)

        @JvmStatic
        fun predicate(sql: String): NativeBuilder.Prd =
            Prd(sql)

        @JvmStatic
        fun parts(
            sql: String,
            expressions: List<*>,
            values: List<*>
        ): List<Any> {
            val parts = ArrayList<Any?>()
            val size = sql.length
            var start = 0
            var isStr = false
            var usedExpressionCount = 0
            var usedValueCount = 0
            for (i in 0 until size) {
                val c = sql[i]
                if (c == '\'') {
                    isStr = !isStr
                } else if (!isStr && c == '%' && i + 1 < size) {
                    val next = sql[i + 1]
                    val nextNext = if (i + 2 < size) sql[i + 2] else '\u0000'
                    if (!nextNext.isLetter() && !nextNext.isDigit()) {
                        when (next) {
                            'e' -> {
                                if (start < i) {
                                    parts.add(sql.substring(start, i))
                                }
                                start = i + 2
                                if (usedExpressionCount >= expressions.size) {
                                    throw IllegalArgumentException("Not enough expressions")
                                }
                                parts.add(expressions[usedExpressionCount])
                                usedExpressionCount++
                            }
                            'v' -> {
                                if (start < i) {
                                    parts.add(sql.substring(start, i))
                                }
                                start = i + 2
                                if (usedValueCount >= values.size) {
                                    throw IllegalArgumentException("Not enough values")
                                }
                                parts.add(values[usedValueCount])
                                usedValueCount++
                            }
                        }
                    }
                }
            }
            if (usedExpressionCount < expressions.size) {
                throw IllegalArgumentException("Too many expressions")
            }
            if (usedValueCount < values.size) {
                throw IllegalArgumentException("Too many values")
            }
            if (start < size) {
                parts.add(sql.substring(start))
            }
            @Suppress("UNCHECKED_CAST")
            return parts as List<Any>
        }
    }
}
