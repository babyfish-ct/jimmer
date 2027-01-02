package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ScalarProviderUtils.toSql
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import java.time.LocalDate
import java.time.temporal.Temporal
import java.util.ArrayList
import java.util.Arrays
import java.util.Date
import java.util.Objects

object Literals {

    private const val NULL_VALUE_MESSAGE =
        "The value of literal expression cannot be null." +
            "Except for `eq` and `ne`, most SQL expressions cannot be constructed " +
            "based on using null, in order to avoid this problem:\n" +
            "- java users can\n" +
            "   Change `whereIf(<cond>, <expression>)` to whereIf(<cond>, () -> <expression>)\n" +
            "- kotlin users can\n" +
            "   Change `if (value !== null) where(<expression>)` to `value?.let { where(<expression>) }`"

    @JvmStatic
    fun string(value: String?): StringExpression =
        Str(checkLiteralValue(value))

    @JvmStatic
    fun <N> number(value: N?): NumericExpression<N>
        where N : Number, N : Comparable<N> =
        Num(checkLiteralValue(value))

    @JvmStatic
    fun <T> date(value: T?): DateExpression<T>
        where T : Date, T : Comparable<Date> =
        Dt(checkLiteralValue(value))

    @JvmStatic
    fun <T> temporal(value: T?): TemporalExpression<T>
        where T : Temporal, T : Comparable<*> =
        Tp(checkLiteralValue(value))

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T : Comparable<*>> comparable(value: T?): ComparableExpression<T> {
        val v = checkLiteralValue(value)
        if (v is String) {
            return string(v) as ComparableExpression<T>
        }
        if (v is Number) {
            return newNum<Int>(v) as ComparableExpression<T>
        }
        if (v is Date) {
            return Dt<Date>(v) as ComparableExpression<T>
        }
        if (v is Temporal) {
            return newTemporal<LocalDate>(v) as ComparableExpression<T>
        }
        return Cmp(v)
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T> any(value: T): Expression<T> {
        if (value is String) {
            return string(value) as Expression<T>
        }
        if (value is Number) {
            return newNum<Int>(value) as Expression<T>
        }
        if (value is Date) {
            return Dt<Date>(value) as Expression<T>
        }
        if (value is Temporal) {
            return newTemporal<LocalDate>(value) as Expression<T>
        }
        if (value is Comparable<*>) {
            return comparable(value) as Expression<T>
        }
        if (value is Expression<*>) {
            return value as Expression<T>
        }
        return Any<kotlin.Any>(checkLiteralValue<kotlin.Any>(value)) as Expression<T>
    }

    @JvmStatic
    fun bind(mayBeLiteral: Expression<*>, expression: Expression<*>) {
        if (mayBeLiteral !is LiteralExpressionImplementor<*>) {
            return
        }
        if (expression is PropExpression<*>) {
            mayBeLiteral.bindProp((expression as PropExpressionImplementor<*>).prop)
        } else if (expression is TupleExpressionImplementor<*>) {
            val size = expression.size()
            val props = arrayOfNulls<ImmutableProp>(size)
            var hasProp = false
            for (i in 0 until size) {
                val expr = expression[i]
                if (expr is PropExpression<*>) {
                    props[i] = (expr as PropExpressionImplementor<*>).prop
                    hasProp = true
                }
            }
            if (hasProp) {
                mayBeLiteral.bindProps(props)
            }
        }
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun convert(
        literals: Collection<*>?,
        expression: Expression<*>,
        sqlClient: JSqlClientImplementor
    ): Collection<*>? {
        if (literals == null || literals.isEmpty()) {
            return literals
        }
        if (expression is PropExpression<*>) {
            val prop = (expression as PropExpressionImplementor<*>).prop
            val scalarProvider = sqlClient.getScalarProvider<kotlin.Any, kotlin.Any>(prop)
                ?: return literals
            val newLiterals = ArrayList<kotlin.Any?>(literals.size)
            for (literal in literals) {
                try {
                    newLiterals.add(
                        if (literal != null) {
                            toSql(literal, scalarProvider, sqlClient.dialect)
                        } else {
                            null
                        }
                    )
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "Cannot convert the value \"" +
                            literal +
                            "\" of prop \"" +
                            prop +
                            "\" by scalar provider \"" +
                            scalarProvider.javaClass.name +
                            "\"",
                        ex
                    )
                }
            }
            return newLiterals
        } else if (expression is TupleExpressionImplementor<*>) {
            val size = expression.size()
            val props = arrayOfNulls<ImmutableProp>(size)
            val scalarProviders = arrayOfNulls<ScalarProvider<kotlin.Any, kotlin.Any>>(size)
            var hasScalarProvider = false
            for (i in 0 until size) {
                val expr = expression[i]
                if (expr is PropExpression<*>) {
                    val prop = (expr as PropExpressionImplementor<*>).prop
                    val scalarProvider = sqlClient.getScalarProvider<kotlin.Any, kotlin.Any>(prop)
                    if (scalarProvider != null) {
                        props[i] = prop
                        scalarProviders[i] = scalarProvider
                        hasScalarProvider = true
                    }
                }
            }
            if (!hasScalarProvider) {
                return literals
            }
            val newLiterals = ArrayList<kotlin.Any?>(literals.size)
            for (literal in literals) {
                newLiterals.add(
                    (literal as TupleImplementor).convert { value: kotlin.Any?, index: Int ->
                        if (value != null) {
                            val scalarProvider = scalarProviders[index]
                            if (scalarProvider != null) {
                                try {
                                    return@convert toSql(literal as kotlin.Any, scalarProvider, sqlClient.dialect)
                                } catch (ex: Exception) {
                                    throw ExecutionException(
                                        "Cannot convert the tuple item[" +
                                            "index" +
                                            "] of prop \"" +
                                            props[index] +
                                            "\" by scalar provider \"" +
                                            scalarProvider.javaClass.name +
                                            "\"",
                                        ex
                                    )
                                }
                            }
                        }
                        value
                    }
                )
            }
            return newLiterals
        } else {
            return literals
        }
    }

    private fun <T : kotlin.Any> checkLiteralValue(value: T?): T {
        if (value == null) {
            throw IllegalArgumentException(NULL_VALUE_MESSAGE)
        }
        return value
    }

    @Suppress("UNCHECKED_CAST")
    private fun <N> newNum(value: kotlin.Any): NumericExpression<N>
        where N : Number, N : Comparable<N> =
        Num(value as N)

    @Suppress("UNCHECKED_CAST")
    private fun <N> newTemporal(value: kotlin.Any): TemporalExpression<N>
        where N : Temporal, N : Comparable<*> =
        Tp(value as N)

    private open class Any<T : kotlin.Any>(
        value: T
    ) : AbstractExpression<T>(), LiteralExpressionImplementor<T> {

        private val value: T = value

        // Single
        private var matchedProp: ImmutableProp? = null

        // Tuple
        private var matchedProps: Array<ImmutableProp?>? = null

        override fun getValue(): T = value

        @Suppress("UNCHECKED_CAST")
        override val type: Class<T>
            get() = value.javaClass as Class<T>

        override fun accept(visitor: AstVisitor) {}

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            if (builder is BatchSqlBuilder) {
                builder.rawVariable(finalValue(builder.sqlClient()))
            } else {
                builder.assertSimple().variable(finalValue(builder.sqlClient()))
            }
        }

        private fun finalValue(sqlClient: JSqlClientImplementor): kotlin.Any? {
            val prop = matchedProp
            if (prop != null) {
                val scalarProvider = sqlClient.getScalarProvider<kotlin.Any, kotlin.Any>(prop)
                if (scalarProvider != null) {
                    try {
                        return toSql(value, scalarProvider, sqlClient.dialect)
                    } catch (ex: Exception) {
                        throw ExecutionException(
                            "Cannot convert the value \"" +
                                value +
                                "\" of prop \"" +
                                prop +
                                "\" by the scalar provider \"" +
                                scalarProvider.javaClass.name +
                                "\"",
                            ex
                        )
                    }
                }
            } else {
                val props = matchedProps
                if (props != null) {
                    return (value as TupleImplementor).convert { it: kotlin.Any?, index: Int ->
                        val prop = props[index]!!
                        val scalarProvider = sqlClient.getScalarProvider<kotlin.Any, kotlin.Any>(prop)
                        if (scalarProvider != null) {
                            try {
                                return@convert toSql(it!!, scalarProvider, sqlClient.dialect)
                            } catch (ex: Exception) {
                                throw ExecutionException(
                                    "Cannot convert the tuple item[" +
                                        index +
                                        "] of prop \"" +
                                        props[index] +
                                        "\" by the scalar provider \"" +
                                        scalarProvider.javaClass.name +
                                        "\"",
                                    ex
                                )
                            }
                        }
                        it
                    }
                }
            }
            return Variables.process(value, type, sqlClient)
        }

        override fun determineHasVirtualPredicate(): Boolean = false

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

        override fun precedence(): Int = 0

        override fun bindProp(prop: ImmutableProp) {
            if (matchedProp != null && matchedProp !== prop) {
                throw IllegalStateException(
                    "The matched property of current literal expression has been configured, " +
                        "is the current literal expression is shared by difference parts of SQL DSL?"
                )
            }
            matchedProp = prop
        }

        override fun bindProps(props: Array<ImmutableProp?>) {
            if (matchedProps != null && matchedProps !== props) {
                throw IllegalStateException(
                    "The matched properties of current literal expression has been configured, " +
                        "is the current literal expression is shared by difference parts of SQL DSL?"
                )
            }
            matchedProps = props
        }

        override fun equals(other: kotlin.Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Any<*>
            return value == other.value &&
                matchedProp == other.matchedProp &&
                Arrays.equals(matchedProps, other.matchedProps)
        }

        override fun hashCode(): Int {
            var result = Objects.hash(value, matchedProp)
            result = 31 * result + Arrays.hashCode(matchedProps)
            return result
        }
    }

    private class Str(value: String) : Any<String>(value), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    private class Num<N>(value: N) : Any<N>(value), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class Dt<T>(value: T) : Any<T>(value), DateExpressionImplementor<T>
        where T : Date, T : Comparable<Date>

    private class Tp<T>(value: T) : Any<T>(value), TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    private class Cmp<T : Comparable<*>>(value: T) : Any<T>(value), ComparableExpressionImplementor<T>
}
