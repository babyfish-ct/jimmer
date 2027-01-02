package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NativeBuilder
import org.babyfish.jimmer.sql.ast.TemporalExpression
import java.time.temporal.Temporal
import java.util.Date

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeNull(): T = null as T

open class ExpressionFactories private constructor() {

    private object Str : Expression.StringFactory {

        override fun sqlBuilder(sql: String): NativeBuilder.Str =
            NativeBuilderImpl.string(sql)

        override fun <C> caseBuilder(value: C): SimpleCaseBuilder.Str<C> =
            caseBuilder(Literals.any<C>(value))

        override fun <C> caseBuilder(expression: Expression<C>): SimpleCaseBuilder.Str<C> =
            SimpleCaseBuilder.Str(expression)

        override fun caseBuilder(): CaseBuilder.Str =
            CaseBuilder.Str()
    }

    private object Num : Expression.NumericFactory {

        override fun <N> sqlBuilder(type: Class<N>, sql: String): NativeBuilder.Num<N>
            where N : Number, N : Comparable<N> =
            NativeBuilderImpl.numeric(type, sql)

        override fun <C, N> caseBuilder(type: Class<N>, value: C): SimpleCaseBuilder.Num<C, N>
            where N : Number, N : Comparable<N> =
            caseBuilder(type, Literals.any<C>(value))

        override fun <C, N> caseBuilder(type: Class<N>, expression: Expression<C>): SimpleCaseBuilder.Num<C, N>
            where N : Number, N : Comparable<N> =
            SimpleCaseBuilder.Num(type, expression)

        override fun <N> caseBuilder(type: Class<N>): CaseBuilder.Num<N>
            where N : Number, N : Comparable<N> =
            CaseBuilder.Num(type)
    }

    private object Dt : Expression.DateFactory {

        override fun <T> sqlBuilder(type: Class<T>, sql: String): NativeBuilder.Dt<T>
            where T : Date, T : Comparable<Date> =
            unsafeNull()

        override fun <C, T> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder.Cmp<C, T>
            where T : Date, T : Comparable<Date> =
            unsafeNull()

        override fun <C, T> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder.Cmp<C, T>
            where T : Date, T : Comparable<Date> =
            unsafeNull()

        override fun <T> caseBuilder(type: Class<T>): CaseBuilder.Cmp<T>
            where T : Date, T : Comparable<Date> =
            unsafeNull()
    }

    private object Cmp : Expression.ComparableFactory {

        override fun <T : Comparable<*>> sqlBuilder(type: Class<T>, sql: String): NativeBuilder.Cmp<T> =
            NativeBuilderImpl.comparable(type, sql)

        override fun <C, T : Comparable<*>> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder.Cmp<C, T> =
            caseBuilder(type, Literals.any<C>(value))

        override fun <C, T : Comparable<*>> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder.Cmp<C, T> =
            SimpleCaseBuilder.Cmp(type, expression)

        override fun <T : Comparable<*>> caseBuilder(type: Class<T>): CaseBuilder.Cmp<T> =
            CaseBuilder.Cmp(type)
    }

    private object Any : Expression.AnyFactory {

        override fun <T> sqlBuilder(type: Class<T>, sql: String): NativeBuilder<T> =
            NativeBuilderImpl.any(type, sql)

        override fun <C, T> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder<C, T> =
            caseBuilder(type, Literals.any<C>(value))

        override fun <C, T> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder<C, T> =
            SimpleCaseBuilder(type, expression)

        override fun <T> caseBuilder(type: Class<T>): CaseBuilder<T> =
            CaseBuilder(type)
    }

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <F> of(factoryType: Class<F>): F {
            if (factoryType == Expression.StringFactory::class.java) {
                return Str as F
            }
            if (factoryType == Expression.NumericFactory::class.java) {
                return Num as F
            }
            if (factoryType == Expression.ComparableFactory::class.java) {
                return Cmp as F
            }
            if (factoryType == Expression.AnyFactory::class.java) {
                return Any as F
            }
            throw IllegalStateException(
                "Unknown factory type \"" +
                    factoryType.name +
                    "\""
            )
        }
    }
}
