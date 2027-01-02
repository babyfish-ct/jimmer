package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.expr.*
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.compat.PlatformTemporal
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import org.babyfish.jimmer.sql.ast.impl.NativeBuilderImpl
import kotlin.reflect.KClass
import org.babyfish.jimmer.sql.kt.ast.expression.timeDiffNode
import org.babyfish.jimmer.sql.kt.ast.expression.timePlusNode

private fun renderText(node: ExpressionNode<*>): String {
    val ctx = SqlRenderContext()
    node.render(ctx)
    return ctx.buildCommand().sql
}

interface Expression<T> : Selection<T> {
    fun expressionNode(): ExpressionNode<T>

    fun eqIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") eq(other) else null
    fun eqIf(other: T?): Predicate? = eqIf(true, other)
    fun neIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") ne(other) else null
    fun neIf(other: T?): Predicate? = neIf(true, other)
    fun inIf(condition: Boolean, values: Collection<T>?): Predicate? =
        if (condition && values != null) `in`(values) else null
    fun inIf(values: Collection<T>?): Predicate? = inIf(true, values)
    fun notInIf(condition: Boolean, values: Collection<T>?): Predicate? =
        if (condition && values != null) notIn(values) else null
    fun notInIf(values: Collection<T>?): Predicate? = notInIf(true, values)
    fun eq(other: Expression<T>): Predicate = when {
        other.expressionNode() === NullExpression -> isNull()
        expressionNode() === NullExpression -> other.isNull()
        else -> NativePredicate(expressionNode().eq(other.expressionNode()))
    }
    fun eq(other: T?): Predicate = NativePredicate(expressionNode().eq(ConstantExpression(other)))
    fun ne(other: Expression<T>): Predicate = when {
        other.expressionNode() === NullExpression -> isNotNull()
        expressionNode() === NullExpression -> other.isNotNull()
        else -> NativePredicate(expressionNode().ne(other.expressionNode()))
    }
    fun ne(other: T?): Predicate = NativePredicate(expressionNode().ne(ConstantExpression(other)))
    fun isNull(): Predicate = NativePredicate(expressionNode().isNull())
    fun isNotNull(): Predicate = NativePredicate(expressionNode().isNotNull())
    fun `in`(values: Collection<T>): Predicate =
        NativePredicate(expressionNode().inList(values.map { ConstantExpression(it) }))
    fun nullableIn(values: Collection<T>): Predicate =
        NativePredicate(InPredicate(expressionNode(), values.map { ConstantExpression(it) }, nullable = true))
    fun nullableInIf(condition: Boolean, values: Collection<T>?): Predicate? =
        if (condition && values != null) nullableIn(values) else null
    fun nullableInIf(values: Collection<T>?): Predicate? = nullableInIf(true, values)
    fun notIn(values: Collection<T>): Predicate =
        NativePredicate(expressionNode().notInList(values.map { ConstantExpression(it) }))
    fun nullableNotIn(values: Collection<T>): Predicate =
        NativePredicate(InPredicate(expressionNode(), values.map { ConstantExpression(it) }, negated = true, nullable = true))
    fun nullableNotInIf(condition: Boolean, values: Collection<T>?): Predicate? =
        if (condition && values != null) nullableNotIn(values) else null
    fun nullableNotInIf(values: Collection<T>?): Predicate? = nullableNotInIf(true, values)
    fun expressionIn(operands: Collection<Expression<T>>): Predicate =
        NativePredicate(InPredicate(expressionNode(), operands.map { it.expressionNode() }))
    fun expressionNotIn(operands: Collection<Expression<T>>): Predicate =
        NativePredicate(InPredicate(expressionNode(), operands.map { it.expressionNode() }, negated = true))
    fun count(): NumericExpression<Long> = NativeNumeric(Expressions.count(expressionNode()))
    fun count(distinct: Boolean): NumericExpression<Long> =
        NativeNumeric(if (distinct) Expressions.countDistinct(expressionNode()) else Expressions.count(expressionNode()))
    fun coalesce(defaultValue: T): Expression<T> =
        NativeExpression(CoalesceExpression(listOf(expressionNode(), ConstantExpression(defaultValue))))
    fun coalesce(defaultExpr: Expression<T>): Expression<T> =
        NativeExpression(CoalesceExpression(listOf(expressionNode(), defaultExpr.expressionNode())))
    fun coalesceBuilder(): CoalesceBuilder<T> = CoalesceBuilder(this)
    fun asc(): Order = Order(this, OrderMode.ASC, NullOrderMode.UNSPECIFIED)
    fun desc(): Order = Order(this, OrderMode.DESC, NullOrderMode.UNSPECIFIED)
    fun renderTo(context: SqlRenderContext) = expressionNode().render(context)

    private class LegacySqlTemplateNode<T>(
        private val sql: String,
        private val arguments: List<Expression<*>>
    ) : ExpressionNode<T> {
        override fun render(context: SqlRenderContext) {
            var index = 0
            for (ch in sql) {
                if (ch == '?' && index < arguments.size) {
                    arguments[index++].expressionNode().render(context)
                } else {
                    context.append(ch.toString())
                }
            }
            if (index != arguments.size) {
                throw IllegalArgumentException(
                    "SQL template expects $index expression(s), but ${arguments.size} were provided"
                )
            }
        }
    }

    interface StringFactory {
        fun value(value: String): StringExpression
        fun sql(sql: String): StringExpression = sqlBuilder(sql).build()
        fun sql(sql: String, vararg expressions: Expression<*>): StringExpression {
            val builder = sqlBuilder(sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }
        fun sqlBuilder(sql: String): NativeBuilder.Str = NativeBuilderImpl.string(sql)
    }

    interface NumericFactory {
        fun <N> value(value: N): NumericExpression<N> where N : Number, N : Comparable<N>
        fun <N> sql(type: KClass<N>, sql: String): NumericExpression<N>
            where N : Number, N : Comparable<N> = sqlBuilder(type, sql).build()
        fun <N> sql(
            type: KClass<N>,
            sql: String,
            vararg expressions: Expression<*>
        ): NumericExpression<N> where N : Number, N : Comparable<N> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }
        fun <N> sqlBuilder(type: KClass<N>, sql: String): NativeBuilder.Num<N>
            where N : Number, N : Comparable<N> = NativeBuilderImpl.numeric(sql)
    }

    companion object {
        fun string(): StringFactory = object : StringFactory {
            override fun value(value: String): StringExpression = NativeString(ConstantExpression(value))
            override fun sql(sql: String): StringExpression = NativeString(RawExpression(sql))
        }
        fun numeric(): NumericFactory = object : NumericFactory {
            override fun <N> value(value: N): NumericExpression<N> where N : Number, N : Comparable<N> =
                NativeNumeric(ConstantExpression(value))
        }
        fun <T> value(value: T): Expression<T> = NativeExpression(ConstantExpression(value))
        fun value(value: PlatformDate): DateExpression<PlatformDate> =
            NativeDateExpression(ConstantExpression(value))
        fun <T : PlatformTemporal> temporal(value: T): TemporalExpression<T> where T : Comparable<T> =
            NativeTemporalExpression(ConstantExpression(value))
        fun value(value: String): StringExpression = NativeString(ConstantExpression(value))
        fun value(value: Int): NumericExpression<Int> = NativeNumeric(ConstantExpression(value))
        fun value(value: Long): NumericExpression<Long> = NativeNumeric(ConstantExpression(value))
        fun value(value: Double): NumericExpression<Double> = NativeNumeric(ConstantExpression(value))
        fun value(value: Float): NumericExpression<Float> = NativeNumeric(ConstantExpression(value))
        fun constant(value: String): StringExpression = NativeString(ConstantExpression(value))
        fun <N> constant(value: N): NumericExpression<N> where N : Number, N : Comparable<N> =
            NativeNumeric(ConstantExpression(value))
        fun <T> nullValue(): Expression<T> =
            NativeExpression(NullExpression as ExpressionNode<T>)
        fun <T> column(sql: String, type: DbType? = null): Expression<T> =
            NativeExpression(ColumnExpression(sql, type))
        fun <T> sql(sql: String): Expression<T> =
            NativeExpression(RawExpression(sql))
        fun <T> sql(sql: String, vararg values: T): Expression<T> {
            val ctx = SqlRenderContext()
            values.forEach { ctx.bind(it) }
            val node = RawExpression<T>(sql, ctx.buildCommand().parameters.map {
                ConstantExpression(it.value, it.type)
            })
            return NativeExpression(node)
        }

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2> tuple(
            e1: Expression<T1>,
            e2: Expression<T2>
        ): Expression<Tuple2<T1, T2>> =
            NativeExpression(
                Expressions.tuple(e1.expressionNode(), e2.expressionNode())
                    as ExpressionNode<Tuple2<T1, T2>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3> tuple(
            e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>
        ): Expression<Tuple3<T1, T2, T3>> =
            NativeExpression(
                Expressions.tuple(e1.expressionNode(), e2.expressionNode(), e3.expressionNode())
                    as ExpressionNode<Tuple3<T1, T2, T3>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4> tuple(
            e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>
        ): Expression<Tuple4<T1, T2, T3, T4>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode()
                ) as ExpressionNode<Tuple4<T1, T2, T3, T4>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4, T5> tuple(
e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>,
            e5: Expression<T5>,
        ): Expression<Tuple5<T1, T2, T3, T4, T5>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode(),
                    e5.expressionNode()
                ) as ExpressionNode<Tuple5<T1, T2, T3, T4, T5>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4, T5, T6> tuple(
e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>,
            e5: Expression<T5>,
            e6: Expression<T6>,
        ): Expression<Tuple6<T1, T2, T3, T4, T5, T6>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode(),
                    e5.expressionNode(),
                    e6.expressionNode()
                ) as ExpressionNode<Tuple6<T1, T2, T3, T4, T5, T6>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4, T5, T6, T7> tuple(
e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>,
            e5: Expression<T5>,
            e6: Expression<T6>,
            e7: Expression<T7>,
        ): Expression<Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode(),
                    e5.expressionNode(),
                    e6.expressionNode(),
                    e7.expressionNode()
                ) as ExpressionNode<Tuple7<T1, T2, T3, T4, T5, T6, T7>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4, T5, T6, T7, T8> tuple(
e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>,
            e5: Expression<T5>,
            e6: Expression<T6>,
            e7: Expression<T7>,
            e8: Expression<T8>,
        ): Expression<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode(),
                    e5.expressionNode(),
                    e6.expressionNode(),
                    e7.expressionNode(),
                    e8.expressionNode()
                ) as ExpressionNode<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>
            )

        @Suppress("UNCHECKED_CAST")
        fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> tuple(
e1: Expression<T1>,
            e2: Expression<T2>,
            e3: Expression<T3>,
            e4: Expression<T4>,
            e5: Expression<T5>,
            e6: Expression<T6>,
            e7: Expression<T7>,
            e8: Expression<T8>,
            e9: Expression<T9>,
        ): Expression<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
            NativeExpression(
                Expressions.tuple(
                    e1.expressionNode(),
                    e2.expressionNode(),
                    e3.expressionNode(),
                    e4.expressionNode(),
                    e5.expressionNode(),
                    e6.expressionNode(),
                    e7.expressionNode(),
                    e8.expressionNode(),
                    e9.expressionNode()
                ) as ExpressionNode<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>
            )
    }
}

interface ComparableExpression<T : Comparable<*>> : Expression<T> {
    fun lt(other: Expression<T>): Predicate
    fun lt(other: T): Predicate
    fun le(other: Expression<T>): Predicate
    fun le(other: T): Predicate
    fun gt(other: Expression<T>): Predicate
    fun gt(other: T): Predicate
    fun ge(other: Expression<T>): Predicate
    fun ge(other: T): Predicate

    fun ltIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") lt(other) else null

    fun ltIf(other: T?): Predicate? = ltIf(true, other)

    fun leIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") le(other) else null

    fun leIf(other: T?): Predicate? = leIf(true, other)

    fun gtIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") gt(other) else null

    fun gtIf(other: T?): Predicate? = gtIf(true, other)

    fun geIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") ge(other) else null

    fun geIf(other: T?): Predicate? = geIf(true, other)

    fun between(min: T, max: T): Predicate = ge(min).and(le(max))

    fun between(min: Expression<T>, max: Expression<T>): Predicate = ge(min).and(le(max))

    fun notBetween(min: T, max: T): Predicate =
        NativePredicate(LegacyBetweenNode(expressionNode(), ConstantExpression(min), ConstantExpression(max), true))

    fun notBetween(min: Expression<T>, max: Expression<T>): Predicate =
        NativePredicate(LegacyBetweenNode(expressionNode(), min.expressionNode(), max.expressionNode(), true))

    fun betweenIf(condition: Boolean, min: T?, max: T?): Predicate? {
        if (!condition) return null
        return when {
            min == null && max == null -> null
            min == null -> le(max!!)
            max == null -> ge(min)
            else -> between(min, max)
        }
    }

    fun betweenIf(min: T?, max: T?): Predicate? = betweenIf(true, min, max)

    fun notBetweenIf(condition: Boolean, min: T?, max: T?): Predicate? {
        if (!condition) return null
        return when {
            min == null && max == null -> null
            min == null -> gt(max!!)
            max == null -> lt(min)
            else -> notBetween(min, max)
        }
    }

    fun notBetweenIf(min: T?, max: T?): Predicate? = notBetweenIf(true, min, max)

    override fun coalesce(defaultValue: T): ComparableExpression<T> =
        NativeComparable(CoalesceExpression(listOf(expressionNode(), ConstantExpression(defaultValue))))

    override fun coalesce(defaultExpr: Expression<T>): ComparableExpression<T> =
        NativeComparable(CoalesceExpression(listOf(expressionNode(), defaultExpr.expressionNode())))

    override fun coalesceBuilder(): CoalesceBuilder.Cmp<T> = CoalesceBuilder.Cmp(this)
}



interface DateExpression<T> : ComparableExpression<T>
    where T : PlatformDate, T : Comparable<PlatformDate> {

    fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T>

    fun plus(value: Long, timeUnit: SqlTimeUnit): DateExpression<T> =
        plus(NativeNumeric(ConstantExpression(value)), timeUnit)

    fun minus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T> {
        val negated: Expression<Long> =
            if (value is NumericExpression<*>) {
                (value as NumericExpression<Long>).unaryMinus()
            } else {
                NativeExpression(UnaryExpression("-", value.expressionNode(), DbType.LONG))
            }
        return plus(negated, timeUnit)
    }

    fun minus(value: Long, timeUnit: SqlTimeUnit): DateExpression<T> =
        plus(-value, timeUnit)

    fun diff(other: DateExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float>

    fun diff(other: T, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        diff(NativeDateExpression(ConstantExpression(other)), timeUnit)

    override fun coalesce(defaultValue: T): DateExpression<T>

    override fun coalesce(defaultExpr: Expression<T>): DateExpression<T>

    override fun coalesceBuilder(): CoalesceBuilder.Dt<T>
}

interface TemporalExpression<T> : ComparableExpression<T>
    where T : PlatformTemporal, T : Comparable<T> {

    fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T>

    fun plus(value: Long, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        plus(NativeNumeric(ConstantExpression(value)), timeUnit)

    fun minus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T> {
        val negated: Expression<Long> =
            if (value is NumericExpression<*>) {
                (value as NumericExpression<Long>).unaryMinus()
            } else {
                NativeExpression(UnaryExpression("-", value.expressionNode(), DbType.LONG))
            }
        return plus(negated, timeUnit)
    }

    fun minus(value: Long, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        plus(-value, timeUnit)

    fun diff(other: TemporalExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float>

    fun diff(other: T, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        diff(NativeTemporalExpression(ConstantExpression(other)), timeUnit)

    override fun coalesce(defaultValue: T): TemporalExpression<T>

    override fun coalesce(defaultExpr: Expression<T>): TemporalExpression<T>

    override fun coalesceBuilder(): CoalesceBuilder.Tp<T>
}

internal class NativeDateExpression<T>(
    private val node: ExpressionNode<T>
) : DateExpression<T> where T : PlatformDate, T : Comparable<PlatformDate> {
    override fun expressionNode(): ExpressionNode<T> = node
    override fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): DateExpression<T> =
        NativeDateExpression(timePlusNode(node, value.expressionNode(), timeUnit))
    override fun diff(other: DateExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        NativeNumeric(timeDiffNode(node, other.expressionNode(), timeUnit))
    override fun coalesce(defaultValue: T): DateExpression<T> =
        NativeDateExpression(CoalesceExpression(listOf(node, ConstantExpression(defaultValue))))
    override fun coalesce(defaultExpr: Expression<T>): DateExpression<T> =
        NativeDateExpression(CoalesceExpression(listOf(node, defaultExpr.expressionNode())))

    override fun coalesceBuilder(): CoalesceBuilder.Dt<T> = CoalesceBuilder.Dt(this)
    override fun lt(other: Expression<T>): Predicate = NativePredicate(node.lt(other.expressionNode()))
    override fun lt(other: T): Predicate = NativePredicate(node.lt(ConstantExpression(other)))
    override fun le(other: Expression<T>): Predicate = NativePredicate(node.le(other.expressionNode()))
    override fun le(other: T): Predicate = NativePredicate(node.le(ConstantExpression(other)))
    override fun gt(other: Expression<T>): Predicate = NativePredicate(node.gt(other.expressionNode()))
    override fun gt(other: T): Predicate = NativePredicate(node.gt(ConstantExpression(other)))
    override fun ge(other: Expression<T>): Predicate = NativePredicate(node.ge(other.expressionNode()))
    override fun ge(other: T): Predicate = NativePredicate(node.ge(ConstantExpression(other)))
}

internal class NativeTemporalExpression<T>(
    private val node: ExpressionNode<T>
) : TemporalExpression<T> where T : PlatformTemporal, T : Comparable<T> {
    override fun expressionNode(): ExpressionNode<T> = node
    override fun plus(value: Expression<Long>, timeUnit: SqlTimeUnit): TemporalExpression<T> =
        NativeTemporalExpression(NativeTemporalPlusNode(node, value.expressionNode(), timeUnit))
    override fun diff(other: TemporalExpression<T>, timeUnit: SqlTimeUnit): NumericExpression<Float> =
        NativeNumeric(NativeTemporalDiffNode(node, other.expressionNode(), timeUnit))
    override fun coalesce(defaultValue: T): TemporalExpression<T> =
        NativeTemporalExpression(CoalesceExpression(listOf(node, ConstantExpression(defaultValue))))
    override fun coalesce(defaultExpr: Expression<T>): TemporalExpression<T> =
        NativeTemporalExpression(CoalesceExpression(listOf(node, defaultExpr.expressionNode())))

    override fun coalesceBuilder(): CoalesceBuilder.Tp<T> = CoalesceBuilder.Tp(this)
    override fun lt(other: Expression<T>): Predicate = NativePredicate(node.lt(other.expressionNode()))
    override fun lt(other: T): Predicate = NativePredicate(node.lt(ConstantExpression(other)))
    override fun le(other: Expression<T>): Predicate = NativePredicate(node.le(other.expressionNode()))
    override fun le(other: T): Predicate = NativePredicate(node.le(ConstantExpression(other)))
    override fun gt(other: Expression<T>): Predicate = NativePredicate(node.gt(other.expressionNode()))
    override fun gt(other: T): Predicate = NativePredicate(node.gt(ConstantExpression(other)))
    override fun ge(other: Expression<T>): Predicate = NativePredicate(node.ge(other.expressionNode()))
    override fun ge(other: T): Predicate = NativePredicate(node.ge(ConstantExpression(other)))
}

private class NativeTemporalPlusNode<T : PlatformTemporal>(
    private val raw: ExpressionNode<T>,
    private val value: ExpressionNode<Long>,
    private val timeUnit: SqlTimeUnit
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("dateadd(").append(timeUnit.name.lowercase()).append(", ")
        value.render(context)
        context.append(", ")
        raw.render(context)
        context.append(")")
    }
}

private class NativeTemporalDiffNode<T : PlatformTemporal>(
    private val raw: ExpressionNode<T>,
    private val other: ExpressionNode<T>,
    private val timeUnit: SqlTimeUnit
) : ExpressionNode<Float> {
    override fun render(context: SqlRenderContext) {
        context.append("time_diff(")
        raw.render(context)
        context.append(", ")
        other.render(context)
        context.append(")")
    }
}

interface NumericExpression<N> : ComparableExpression<N> where N : Number, N : Comparable<N> {
    fun plus(other: Expression<N>): NumericExpression<N>
    fun plus(other: N): NumericExpression<N>
    fun minus(other: Expression<N>): NumericExpression<N>
    fun minus(other: N): NumericExpression<N>
    fun times(other: Expression<N>): NumericExpression<N>
    fun times(other: N): NumericExpression<N>
    fun div(other: Expression<N>): NumericExpression<N>
    fun div(other: N): NumericExpression<N>
    fun rem(other: Expression<N>): NumericExpression<N>
    fun rem(other: N): NumericExpression<N>
    fun unaryMinus(): NumericExpression<N>
    fun sum(): NumericExpression<N>
    fun sumAsLong(): NumericExpression<Long>
    fun min(): NumericExpression<N>
    fun max(): NumericExpression<N>
    fun avg(): NumericExpression<Double>
    override fun lt(other: Expression<N>): Predicate
    override fun lt(other: N): Predicate
    override fun le(other: Expression<N>): Predicate
    override fun le(other: N): Predicate
    override fun gt(other: Expression<N>): Predicate
    override fun gt(other: N): Predicate
    override fun ge(other: Expression<N>): Predicate
    override fun ge(other: N): Predicate
    override fun coalesce(defaultValue: N): NumericExpression<N> =
        NativeNumeric(CoalesceExpression(listOf(expressionNode(), ConstantExpression(defaultValue))))
    override fun coalesce(defaultExpr: Expression<N>): NumericExpression<N> =
        NativeNumeric(CoalesceExpression(listOf(expressionNode(), defaultExpr.expressionNode())))

    override fun coalesceBuilder(): CoalesceBuilder.Num<N> = CoalesceBuilder.Num(this)
}

interface StringExpression : ComparableExpression<String> {
    fun plus(other: Expression<String>): StringExpression
    fun plus(other: String): StringExpression
    fun like(pattern: String, mode: LikeMode = LikeMode.ANYWHERE): Predicate
    fun like(pattern: String): Predicate = like(pattern, LikeMode.ANYWHERE)
    fun likeIf(condition: Boolean, pattern: String?): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) like(pattern, LikeMode.ANYWHERE) else null
    fun likeIf(pattern: String?): Predicate? = likeIf(true, pattern)
    fun like(pattern: Expression<String>, mode: LikeMode = LikeMode.ANYWHERE): Predicate
    fun likeIf(condition: Boolean, pattern: String?, mode: LikeMode): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) like(pattern, mode) else null
    fun likeIf(pattern: String?, mode: LikeMode): Predicate? = likeIf(true, pattern, mode)
    fun ilike(pattern: String, mode: LikeMode = LikeMode.ANYWHERE): Predicate
    fun ilike(pattern: String): Predicate = ilike(pattern, LikeMode.ANYWHERE)
    fun ilikeIf(condition: Boolean, pattern: String?): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) ilike(pattern, LikeMode.ANYWHERE) else null
    fun ilikeIf(pattern: String?): Predicate? = ilikeIf(true, pattern)
    fun ilike(pattern: Expression<String>, mode: LikeMode = LikeMode.ANYWHERE): Predicate
    fun ilikeIf(condition: Boolean, pattern: String?, mode: LikeMode): Predicate? =
        if (condition && pattern != null && pattern.isNotEmpty()) ilike(pattern, mode) else null
    fun ilikeIf(pattern: String?, mode: LikeMode): Predicate? = ilikeIf(true, pattern, mode)
    fun notLike(pattern: String): Predicate
    fun notLike(pattern: Expression<String>): Predicate
    fun lower(): StringExpression
    fun upper(): StringExpression
    fun trim(): StringExpression
    fun ltrim(): StringExpression
    fun rtrim(): StringExpression
    fun replace(target: String, replacement: String): StringExpression
    fun reverse(): StringExpression
    fun lpad(length: Int, padString: String): StringExpression
    fun lpad(length: Expression<Int>, padString: String): StringExpression
    fun rpad(length: Int, padString: String): StringExpression
    fun rpad(length: Expression<Int>, padString: String): StringExpression
    fun left(length: Int): StringExpression
    fun left(length: Expression<Int>): StringExpression
    fun right(length: Int): StringExpression
    fun right(length: Expression<Int>): StringExpression
    fun concat(vararg others: String): StringExpression
    fun concat(vararg others: Expression<String>): StringExpression
    fun substring(start: Int): StringExpression
    fun substring(start: Int, length: Int): StringExpression
    fun substring(start: Expression<Int>): StringExpression
    fun substring(start: Expression<Int>, length: Expression<Int>?): StringExpression
    fun position(substring: String): NumericExpression<Int> = position(substring, null)
    fun position(substring: String, start: Int): NumericExpression<Int> =
        position(substring, NativeNumeric(ConstantExpression(start)))
    fun position(substring: String, start: Expression<Int>?): NumericExpression<Int>
    fun length(): NumericExpression<Int>
    override fun coalesce(defaultValue: String): StringExpression
    override fun coalesce(defaultExpr: Expression<String>): StringExpression
    override fun coalesceBuilder(): CoalesceBuilder.Str
}

interface Predicate : Expression<Boolean> {
    fun and(other: Predicate): Predicate =
        NativePredicate(LogicalPredicate("and", expressionNode() as PredicateNode, other.expressionNode() as PredicateNode))
    fun or(other: Predicate): Predicate =
        NativePredicate(LogicalPredicate("or", expressionNode() as PredicateNode, other.expressionNode() as PredicateNode))
    fun not(): Predicate = NativePredicate(NotPredicate(expressionNode() as PredicateNode))

    companion object {
        fun and(vararg predicates: Predicate?): Predicate? {
            val list = predicates.filterNotNull()
            if (list.isEmpty()) return null
            var r = list[0]
            for (i in 1 until list.size) r = r.and(list[i])
            return r
        }
        fun or(vararg predicates: Predicate?): Predicate? {
            val list = predicates.filterNotNull()
            if (list.isEmpty()) return null
            var r = list[0]
            for (i in 1 until list.size) r = r.or(list[i])
            return r
        }
        fun not(predicate: Predicate?): Predicate? = predicate?.not()
        fun sql(sql: String): Predicate = NativePredicate(RawPredicateNode(sql))
    }
}

private class RawPredicateNode(private val sql: String) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        context.append(sql)
    }
}

internal class NativeExpression<T>(private val node: ExpressionNode<T>) : Expression<T> {
    override fun expressionNode(): ExpressionNode<T> = node
}

internal fun <T> ExpressionNode<T>.asLegacyExpression(): Expression<T> =
    NativeExpression(this)

private class LegacyBetweenNode(
    private val left: ExpressionNode<*>,
    private val min: ExpressionNode<*>,
    private val max: ExpressionNode<*>,
    private val negated: Boolean
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        left.render(context)
        context.append(if (negated) " not between " else " between ")
        min.render(context)
        context.append(" and ")
        max.render(context)
    }
}

internal class NativePredicate(private val node: PredicateNode) : Predicate {
    override fun expressionNode(): ExpressionNode<Boolean> = node
}

internal class NativeComparable<T : Comparable<*>>(
    private val node: ExpressionNode<T>
) : ComparableExpression<T> {
    override fun expressionNode(): ExpressionNode<T> = node
    override fun lt(other: Expression<T>): Predicate = NativePredicate(node.lt(other.expressionNode()))
    override fun lt(other: T): Predicate = NativePredicate(node.lt(ConstantExpression(other)))
    override fun le(other: Expression<T>): Predicate = NativePredicate(node.le(other.expressionNode()))
    override fun le(other: T): Predicate = NativePredicate(node.le(ConstantExpression(other)))
    override fun gt(other: Expression<T>): Predicate = NativePredicate(node.gt(other.expressionNode()))
    override fun gt(other: T): Predicate = NativePredicate(node.gt(ConstantExpression(other)))
    override fun ge(other: Expression<T>): Predicate = NativePredicate(node.ge(other.expressionNode()))
    override fun ge(other: T): Predicate = NativePredicate(node.ge(ConstantExpression(other)))
}

internal class NativeNumeric<N>(
    private val node: ExpressionNode<N>
) : NumericExpression<N> where N : Number, N : Comparable<N> {
    override fun expressionNode(): ExpressionNode<N> = node
    override fun plus(other: Expression<N>): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.PLUS, other.expressionNode()))
    override fun plus(other: N): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.PLUS, ConstantExpression(other)))
    override fun minus(other: Expression<N>): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MINUS, other.expressionNode()))
    override fun minus(other: N): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MINUS, ConstantExpression(other)))
    override fun times(other: Expression<N>): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MULTIPLY, other.expressionNode()))
    override fun times(other: N): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MULTIPLY, ConstantExpression(other)))
    override fun div(other: Expression<N>): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.DIVIDE, other.expressionNode()))
    override fun div(other: N): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.DIVIDE, ConstantExpression(other)))
    override fun rem(other: Expression<N>): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MOD, other.expressionNode()))
    override fun rem(other: N): NumericExpression<N> =
        NativeNumeric(BinaryExpression(node, BinaryOperator.MOD, ConstantExpression(other)))
    override fun unaryMinus(): NumericExpression<N> =
        NativeNumeric(UnaryExpression("-", node, DbType.OTHER))
    override fun sum(): NumericExpression<N> =
        NativeNumeric(AggregationExpression<N>(AggregationKind.SUM, node))
    override fun sumAsLong(): NumericExpression<Long> =
        NativeNumeric(AggregationExpression<Long>(AggregationKind.SUM, node, DbType.LONG))
    override fun min(): NumericExpression<N> =
        NativeNumeric(AggregationExpression<N>(AggregationKind.MIN, node))
    override fun max(): NumericExpression<N> =
        NativeNumeric(AggregationExpression<N>(AggregationKind.MAX, node))
    override fun avg(): NumericExpression<Double> =
        NativeNumeric(AggregationExpression<Double>(AggregationKind.AVG, node, DbType.DOUBLE))
    override fun lt(other: Expression<N>): Predicate = NativePredicate(node.lt(other.expressionNode()))
    override fun lt(other: N): Predicate = NativePredicate(node.lt(ConstantExpression(other)))
    override fun le(other: Expression<N>): Predicate = NativePredicate(node.le(other.expressionNode()))
    override fun le(other: N): Predicate = NativePredicate(node.le(ConstantExpression(other)))
    override fun gt(other: Expression<N>): Predicate = NativePredicate(node.gt(other.expressionNode()))
    override fun gt(other: N): Predicate = NativePredicate(node.gt(ConstantExpression(other)))
    override fun ge(other: Expression<N>): Predicate = NativePredicate(node.ge(other.expressionNode()))
    override fun ge(other: N): Predicate = NativePredicate(node.ge(ConstantExpression(other)))
}

private class PositionNode(
    private val substring: ExpressionNode<String>,
    private val raw: ExpressionNode<String>,
    private val start: ExpressionNode<Int>?
) : ExpressionNode<Int> {
    override fun render(context: SqlRenderContext) {
        context.append("position(")
        substring.render(context)
        context.append(" in ")
        raw.render(context)
        if (start != null) {
            context.append(", ")
            start.render(context)
        }
        context.append(")")
    }
}

internal class NativeString(private val node: ExpressionNode<String>) : StringExpression {
    override fun expressionNode(): ExpressionNode<String> = node
    override fun plus(other: Expression<String>): StringExpression =
        NativeString(BinaryExpression(node, BinaryOperator.PLUS, other.expressionNode()))
    override fun plus(other: String): StringExpression =
        NativeString(BinaryExpression(node, BinaryOperator.PLUS, ConstantExpression(other)))
    override fun like(pattern: String, mode: LikeMode): Predicate =
        NativePredicate(node.like(ConstantExpression(pattern), mode))
    override fun like(pattern: Expression<String>, mode: LikeMode): Predicate =
        NativePredicate(node.like(pattern.expressionNode(), mode))
    override fun ilike(pattern: String, mode: LikeMode): Predicate =
        NativePredicate(LikePredicate(node, ConstantExpression(pattern), mode, caseInsensitive = true))
    override fun ilike(pattern: Expression<String>, mode: LikeMode): Predicate =
        NativePredicate(LikePredicate(node, pattern.expressionNode(), mode, caseInsensitive = true))
    override fun notLike(pattern: String): Predicate =
        NativePredicate(NotPredicate(node.like(ConstantExpression(pattern), LikeMode.ANYWHERE) as PredicateNode))
    override fun notLike(pattern: Expression<String>): Predicate =
        NativePredicate(NotPredicate(node.like(pattern.expressionNode(), LikeMode.ANYWHERE) as PredicateNode))
    override fun lower(): StringExpression = NativeString(RawExpression("lower(" + renderText(node) + ")"))
    override fun upper(): StringExpression = NativeString(RawExpression("upper(" + renderText(node) + ")"))
    override fun trim(): StringExpression = NativeString(RawExpression("trim(" + renderText(node) + ")"))
    override fun ltrim(): StringExpression = NativeString(FunctionExpression("ltrim", listOf(node)))
    override fun rtrim(): StringExpression = NativeString(FunctionExpression("rtrim", listOf(node)))
    override fun replace(target: String, replacement: String): StringExpression =
        NativeString(
            RawExpression(
                "replace(" + renderText(node) + ", '" +
                    target.replace("'", "''") + "', '" +
                    replacement.replace("'", "''") + "')"
            )
        )
    override fun reverse(): StringExpression = NativeString(FunctionExpression("reverse", listOf(node)))
    override fun lpad(length: Int, padString: String): StringExpression =
        lpad(NativeNumeric(ConstantExpression(length)), padString)
    override fun lpad(length: Expression<Int>, padString: String): StringExpression =
        NativeString(FunctionExpression("lpad", listOf(node, length.expressionNode(), ConstantExpression(padString))))
    override fun rpad(length: Int, padString: String): StringExpression =
        rpad(NativeNumeric(ConstantExpression(length)), padString)
    override fun rpad(length: Expression<Int>, padString: String): StringExpression =
        NativeString(FunctionExpression("rpad", listOf(node, length.expressionNode(), ConstantExpression(padString))))
    override fun left(length: Int): StringExpression = left(NativeNumeric(ConstantExpression(length)))
    override fun left(length: Expression<Int>): StringExpression =
        NativeString(FunctionExpression("left", listOf(node, length.expressionNode())))
    override fun right(length: Int): StringExpression = right(NativeNumeric(ConstantExpression(length)))
    override fun right(length: Expression<Int>): StringExpression =
        NativeString(FunctionExpression("right", listOf(node, length.expressionNode())))
    override fun concat(vararg others: String): StringExpression =
        NativeString(FunctionExpression("concat", listOf(node) + others.map { ConstantExpression(it) }))
    override fun concat(vararg others: Expression<String>): StringExpression =
        NativeString(FunctionExpression("concat", listOf(node) + others.map { it.expressionNode() }))
    override fun substring(start: Int): StringExpression = substring(NativeNumeric(ConstantExpression(start)), null)
    override fun substring(start: Int, length: Int): StringExpression =
        substring(NativeNumeric(ConstantExpression(start)), NativeNumeric(ConstantExpression(length)))
    override fun substring(start: Expression<Int>): StringExpression = substring(start, null)
    override fun substring(start: Expression<Int>, length: Expression<Int>?): StringExpression {
        val args = mutableListOf<ExpressionNode<*>>(node, start.expressionNode())
        if (length != null) args += length.expressionNode()
        return NativeString(FunctionExpression("substring", args))
    }
    override fun position(substring: String, start: Expression<Int>?): NumericExpression<Int> =
        NativeNumeric(
            PositionNode(
                ConstantExpression(substring),
                node,
                start?.expressionNode()
            )
        )
    override fun length(): NumericExpression<Int> =
        NativeNumeric(FunctionExpression("length", listOf(node), DbType.INT))
    override fun coalesce(defaultValue: String): StringExpression =
        NativeString(CoalesceExpression(listOf(node, ConstantExpression(defaultValue))))
    override fun coalesce(defaultExpr: Expression<String>): StringExpression =
        NativeString(CoalesceExpression(listOf(node, defaultExpr.expressionNode())))
    override fun coalesceBuilder(): CoalesceBuilder.Str = CoalesceBuilder.Str(this)
    override fun lt(other: Expression<String>): Predicate = NativePredicate(node.lt(other.expressionNode()))
    override fun lt(other: String): Predicate = NativePredicate(node.lt(ConstantExpression(other)))
    override fun le(other: Expression<String>): Predicate = NativePredicate(node.le(other.expressionNode()))
    override fun le(other: String): Predicate = NativePredicate(node.le(ConstantExpression(other)))
    override fun gt(other: Expression<String>): Predicate = NativePredicate(node.gt(other.expressionNode()))
    override fun gt(other: String): Predicate = NativePredicate(node.gt(ConstantExpression(other)))
    override fun ge(other: Expression<String>): Predicate = NativePredicate(node.ge(other.expressionNode()))
    override fun ge(other: String): Predicate = NativePredicate(node.ge(ConstantExpression(other)))
}
