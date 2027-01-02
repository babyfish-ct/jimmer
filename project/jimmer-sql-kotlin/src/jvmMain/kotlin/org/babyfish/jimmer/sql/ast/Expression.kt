package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.impl.CaseBuilder
import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import org.babyfish.jimmer.sql.ast.impl.Constants
import org.babyfish.jimmer.sql.ast.impl.ExpressionFactories
import org.babyfish.jimmer.sql.ast.impl.InExpressionCollectionPredicate
import org.babyfish.jimmer.sql.ast.impl.Literals
import org.babyfish.jimmer.sql.ast.impl.NullExpression
import org.babyfish.jimmer.sql.ast.impl.SimpleCaseBuilder
import org.babyfish.jimmer.sql.ast.impl.Tuples
import org.babyfish.jimmer.sql.ast.impl.util.RowCounts
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.tuple.*
import java.time.temporal.Temporal
import java.util.Date
import java.util.function.Consumer

interface Expression<T> : Selection<T> {

    /**
     * Create `equal` predicate or `is null` predicate.
     *
     * - If `this` is null literal, returns `other.isNull()`
     * - `other` is null literal, returns `this.isNull()`
     *
     * @param other The right operand which cannot be null
     * @return `equal` predicate or `is null` predicate
     * @exception NullPointerException The argument `other` is null
     */
    fun eq(other: Expression<T>): Predicate

    /**
     * Create `equal` predicate or `is null` predicate.
     *
     * If `other` is null, creates an `is null` predicate
     *
     * @param other The right operand which can be null
     * @return `equal` predicate or `is null` predicate
     */
    fun eq(other: T?): Predicate

    /**
     * Create `equal` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other`
     *                  is neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *              returns null directly; otherwise, check if `condition`
     *              is true to decide whether to create predicate
     * @return A predicate or null
     * @see eqIf
     */
    fun eqIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") eq(other) else null

    /**
     * Create `equal` predicate when certain conditions are met.
     *
     * @param other The right operand which can be null, if it is null or empty string,
     *              returns null directly; otherwise, create predicate
     * @return A predicate or null
     * @see eqIf
     */
    fun eqIf(other: T?): Predicate? = eqIf(true, other)

    /**
     * Create `not equal` predicate or `is not null` predicate.
     *
     * - If `this` is null literal, returns `other.isNotNull()`
     * - `other` is null literal, returns `this.isNotNull()`
     *
     * @param other The right operand which cannot be null
     * @return `not equal` predicate or `is not null` predicate
     * @exception NullPointerException The argument `other` is null
     */
    fun ne(other: Expression<T>): Predicate

    /**
     * Create `not equal` predicate or `is not null` predicate.
     *
     * If `other` is null, creates an `is not null` predicate
     *
     * @param other The right operand which can be null
     * @return `not equal` predicate or `is not null` predicate
     */
    fun ne(other: T?): Predicate

    /**
     * Create `not equal` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other`
     *                  is neither null nor empty string, creates predicate;
     *                  otherwise, returns null
     * @param other The right operand which can be null. If it is null or empty string,
     *              returns null directly; otherwise, check if `condition`
     *              is true to decide whether to create predicate
     * @return `not equal` predicate or null
     * @see neIf
     */
    fun neIf(condition: Boolean, other: T?): Predicate? =
        if (condition && other != null && other != "") ne(other) else null

    /**
     * Create `not equal` predicate when certain conditions are met.
     *
     * @param other The right operand which can be null, if it is null or empty string,
     *              returns null directly; otherwise, create predicate
     * @return `not equal` predicate or null
     * @see eqIf
     */
    fun neIf(other: T?): Predicate? = neIf(true, other)

    fun isNull(): Predicate

    fun isNotNull(): Predicate

    /**
     * Create `in` predicate
     *
     * @param values A collection which cannot be null
     * @return `in` predicate
     * @exception NullPointerException The argument `values` is null
     */
    fun `in`(values: Collection<@JvmSuppressWildcards T>): Predicate

    /**
     * Create `nullable in` predicate
     *
     * You can use `(a, b) in ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) in ((1, 2), (5, 6)) or a = 3 and b is null or a = 7 and b is null`
     *
     * @param values A collection which cannot be null
     * @return `in` predicate
     * @exception NullPointerException The argument `values` is null
     */
    fun nullableIn(values: Collection<@JvmSuppressWildcards T>): Predicate

    /**
     * Create `in` predicate when certain conditions are met.
     * @param condition If this argument is true and the `other` is not null, creates predicate;
     *                  otherwise, returns null
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `in` predicate or null
     */
    fun inIf(condition: Boolean, values: Collection<@JvmSuppressWildcards T>?): Predicate? =
        if (condition && values != null) `in`(values) else null

    /**
     * Create `in` predicate when certain conditions are met.
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `in` predicate or null
     */
    fun inIf(values: Collection<@JvmSuppressWildcards T>?): Predicate? = inIf(true, values)

    /**
     * Create `nullable-in` predicate when certain conditions are met.
     *
     * You can use `(a, b) in ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) in ((1, 2), (5, 6)) or a = 3 and b is null or a = 7 and b is null`
     *
     * @param condition If this argument is true and the `other` is not null, creates predicate;
     *                  otherwise, returns null
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `in` predicate or null
     */
    fun nullableInIf(condition: Boolean, values: Collection<@JvmSuppressWildcards T>?): Predicate? =
        if (condition && values != null) nullableIn(values) else null

    /**
     * Create `in` predicate when certain conditions are met.
     *
     * You can use `(a, b) in ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) in ((1, 2), (5, 6)) or a = 3 and b is null or a = 7 and b is null`
     *
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `in` predicate or null
     */
    fun nullableInIf(values: Collection<@JvmSuppressWildcards T>?): Predicate? = nullableInIf(true, values)

    /**
     * Create `not in` predicate
     *
     * @param values A collection which cannot be null
     * @return `not in` predicate
     * @exception NullPointerException The argument `values` is null
     */
    fun notIn(values: Collection<@JvmSuppressWildcards T>): Predicate

    /**
     * Create `nullable not in` predicate
     *
     * You can use `(a, b) not ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) not in ((1, 2), (5, 6)) and (a <> 3 or b is not null) and (a <> 7 or b is not null)`
     *
     * @param values A collection which cannot be null
     * @return `in` predicate
     * @exception NullPointerException The argument `values` is null
     */
    fun nullableNotIn(values: Collection<@JvmSuppressWildcards T>): Predicate

    /**
     * Create `not in` predicate when certain conditions are met.
     * @param condition If this argument is true and the `values` is not null, creates predicate;
     *                  otherwise, returns null
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `not in` predicate or null
     */
    fun notInIf(condition: Boolean, values: Collection<@JvmSuppressWildcards T>?): Predicate? =
        if (condition && values != null) notIn(values) else null

    /**
     * Create `not in` predicate when certain conditions are met.
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `not in` predicate or null
     */
    fun notInIf(values: Collection<@JvmSuppressWildcards T>?): Predicate? = notInIf(true, values)

    /**
     * Create `nullable not in` predicate when certain conditions are met.
     *
     * You can use `(a, b) not ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) not in ((1, 2), (5, 6)) and (a <> 3 or b is not null) and (a <> 7 or b is not null)`
     *
     * @param condition If this argument is true and the `values` is not null, creates predicate;
     *                  otherwise, returns null
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `not in` predicate or null
     */
    fun nullableNotInIf(condition: Boolean, values: Collection<@JvmSuppressWildcards T>?): Predicate? =
        if (condition && values != null) nullableNotIn(values) else null

    /**
     * Create `nullable not in` predicate when certain conditions are met.
     *
     * You can use `(a, b) not ((1, 2), (3, null), (5, 6), (7, null))`,
     * it will be automatically translated to
     * `(a, b) not in ((1, 2), (5, 6)) and (a <> 3 or b is not null) and (a <> 7 or b is not null)`
     *
     * @param values The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `not in` predicate or null
     */
    fun nullableNotInIf(values: Collection<@JvmSuppressWildcards T>?): Predicate? = nullableNotInIf(true, values)

    /**
     * Create `in` predicate
     *
     * @param subQuery A sub query which cannot be null
     * @return `in` predicate
     * @exception NullPointerException The argument `subQuery` is null
     */
    fun `in`(subQuery: TypedSubQuery<T>): Predicate

    /**
     * Create `in` predicate when certain conditions are met.
     * @param condition If this argument is true and the `subQuery` is not null, creates predicate;
     *                  otherwise, returns null
     * @param subQuery The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `in` predicate or null
     */
    fun inIf(condition: Boolean, subQuery: TypedSubQuery<T>?): Predicate? =
        if (condition && subQuery != null) `in`(subQuery) else null

    /**
     * Create `in` predicate when certain conditions are met.
     * @param subQuery The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `in` predicate or null
     */
    fun inIf(subQuery: TypedSubQuery<T>?): Predicate? = inIf(true, subQuery)

    /**
     * Create `not in` predicate
     *
     * @param subQuery A sub query which cannot be null
     * @return `not in` predicate
     * @exception NullPointerException The argument `subQuery` is null
     */
    fun notIn(subQuery: TypedSubQuery<T>): Predicate

    /**
     * Create `not in` predicate when certain conditions are met.
     * @param condition If this argument is true and the `subQuery` is not null, creates predicate;
     *                  otherwise, returns null
     * @param subQuery The right operand which can be null. If it is null,
     *               returns null directly; otherwise, check if `condition`
     *               is true to decide whether to create predicate
     * @return `not in` predicate or null
     */
    fun notInIf(condition: Boolean, subQuery: TypedSubQuery<T>?): Predicate? =
        if (condition && subQuery != null) notIn(subQuery) else null

    /**
     * Create `not in` predicate when certain conditions are met.
     * @param subQuery The right operand which can be null. If it is null,
     *               returns null directly; otherwise, creates predicate
     * @return `not in` predicate or null
     */
    fun notInIf(subQuery: TypedSubQuery<T>?): Predicate? = notInIf(true, subQuery)

    @Suppress("UNCHECKED_CAST")
    fun expressionIn(operands: Collection<@JvmSuppressWildcards Expression<T>>): Predicate =
        InExpressionCollectionPredicate(
            false,
            this,
            operands as Collection<Expression<*>>
        )

    @Suppress("UNCHECKED_CAST")
    fun expressionNotIn(operands: Collection<@JvmSuppressWildcards Expression<T>>): Predicate =
        InExpressionCollectionPredicate(
            true,
            this,
            operands as Collection<Expression<*>>
        )

    fun count(): NumericExpression<Long>

    fun count(distinct: Boolean): NumericExpression<Long>

    fun coalesce(defaultValue: T): Expression<T>

    fun coalesce(defaultExpr: Expression<T>): Expression<T>

    fun coalesceBuilder(): CoalesceBuilder<T>

    fun asc(): Order

    fun desc(): Order

    interface StringFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(String)")
        fun value(value: String): StringExpression = Expression.value(value)

        fun sqlBuilder(sql: String): NativeBuilder.Str

        fun sql(sql: String): StringExpression = sqlBuilder(sql).build()

        fun sql(sql: String, vararg expressions: Expression<*>): StringExpression {
            val builder = sqlBuilder(sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun sql(sql: String, block: Consumer<NativeContext>): StringExpression {
            val builder = sqlBuilder(sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C> caseBuilder(value: C): SimpleCaseBuilder.Str<C>

        fun <C> caseBuilder(expression: Expression<C>): SimpleCaseBuilder.Str<C>

        fun caseBuilder(): CaseBuilder.Str
    }

    interface NumericFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(Number)")
        fun <N> value(value: N): NumericExpression<N>
            where N : Number, N : Comparable<N> = Expression.value(value)

        fun <N> sqlBuilder(type: Class<N>, sql: String): NativeBuilder.Num<N>
            where N : Number, N : Comparable<N>

        fun <N> sql(type: Class<N>, sql: String): NumericExpression<N>
            where N : Number, N : Comparable<N> = sqlBuilder(type, sql).build()

        fun <N> sql(type: Class<N>, sql: String, vararg expressions: Expression<*>): NumericExpression<N>
            where N : Number, N : Comparable<N> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun <N> sql(type: Class<N>, sql: String, block: Consumer<NativeContext>): NumericExpression<N>
            where N : Number, N : Comparable<N> {
            val builder = sqlBuilder(type, sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C, N> caseBuilder(type: Class<N>, value: C): SimpleCaseBuilder.Num<C, N>
            where N : Number, N : Comparable<N>

        fun <C, N> caseBuilder(type: Class<N>, expression: Expression<C>): SimpleCaseBuilder.Num<C, N>
            where N : Number, N : Comparable<N>

        fun <N> caseBuilder(type: Class<N>): CaseBuilder.Num<N>
            where N : Number, N : Comparable<N>
    }

    /*
     * This interface uses `T : Comparable<*>`, not `T : Comparable<T>`,
     * because not all types strictly implement the interface `Comparable<T>`
     */
    interface ComparableFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(Comparable)")
        fun <T : Comparable<*>> value(value: T): ComparableExpression<T> = Expression.value(value)

        fun <T : Comparable<*>> sqlBuilder(type: Class<T>, sql: String): NativeBuilder.Cmp<T>

        fun <T : Comparable<*>> sql(type: Class<T>, sql: String): ComparableExpression<T> =
            sqlBuilder(type, sql).build()

        fun <T : Comparable<*>> sql(type: Class<T>, sql: String, vararg expressions: Expression<*>): ComparableExpression<T> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun <T : Comparable<*>> sql(type: Class<T>, sql: String, block: Consumer<NativeContext>): ComparableExpression<T> {
            val builder = sqlBuilder(type, sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C, T : Comparable<*>> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder.Cmp<C, T>

        fun <C, T : Comparable<*>> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder.Cmp<C, T>

        fun <T : Comparable<*>> caseBuilder(type: Class<T>): CaseBuilder.Cmp<T>
    }

    interface DateFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(Date)")
        fun <T> value(value: T): DateExpression<T>
            where T : Date, T : Comparable<Date> = Expression.value(value)

        fun <T> sqlBuilder(type: Class<T>, sql: String): NativeBuilder.Dt<T>
            where T : Date, T : Comparable<Date>

        fun <T> sql(type: Class<T>, sql: String): ComparableExpression<T>
            where T : Date, T : Comparable<Date> = sqlBuilder(type, sql).build()

        fun <T> sql(type: Class<T>, sql: String, vararg expressions: Expression<*>): ComparableExpression<T>
            where T : Date, T : Comparable<Date> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun <T> sql(type: Class<T>, sql: String, block: Consumer<NativeContext>): ComparableExpression<T>
            where T : Date, T : Comparable<Date> {
            val builder = sqlBuilder(type, sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C, T> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder.Cmp<C, T>
            where T : Date, T : Comparable<Date>

        fun <C, T> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder.Cmp<C, T>
            where T : Date, T : Comparable<Date>

        fun <T> caseBuilder(type: Class<T>): CaseBuilder.Cmp<T>
            where T : Date, T : Comparable<Date>
    }

    interface TemporalFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(Temporal)")
        fun <T> value(value: T): TemporalExpression<T>
            where T : Temporal, T : Comparable<*> = Expression.value(value)

        fun <T> sqlBuilder(type: Class<T>, sql: String): NativeBuilder.Tp<T>
            where T : Temporal, T : Comparable<*>

        fun <T> sql(type: Class<T>, sql: String): ComparableExpression<T>
            where T : Temporal, T : Comparable<*> = sqlBuilder(type, sql).build()

        fun <T> sql(type: Class<T>, sql: String, vararg expressions: Expression<*>): ComparableExpression<T>
            where T : Temporal, T : Comparable<*> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun <T> sql(type: Class<T>, sql: String, block: Consumer<NativeContext>): ComparableExpression<T>
            where T : Temporal, T : Comparable<*> {
            val builder = sqlBuilder(type, sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C, T> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder.Cmp<C, T>
            where T : Temporal, T : Comparable<*>

        fun <C, T> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder.Cmp<C, T>
            where T : Temporal, T : Comparable<*>

        fun <T> caseBuilder(type: Class<T>): CaseBuilder.Cmp<T>
            where T : Temporal, T : Comparable<*>
    }

    interface AnyFactory {

        /**
         * @deprecated Please use [Expression.value]
         */
        @Deprecated("Please use Expression.value(Object)")
        fun <T> value(value: T): Expression<T> = Expression.value(value)

        fun <T> sqlBuilder(type: Class<T>, sql: String): NativeBuilder<T>

        fun <T> sql(type: Class<T>, sql: String): Expression<T> = sqlBuilder(type, sql).build()

        fun <T> sql(type: Class<T>, sql: String, vararg expressions: Expression<*>): Expression<T> {
            val builder = sqlBuilder(type, sql)
            for (expression in expressions) {
                builder.expression(expression)
            }
            return builder.build()
        }

        fun <T> sql(type: Class<T>, sql: String, block: Consumer<NativeContext>): Expression<T> {
            val builder = sqlBuilder(type, sql)
            block.accept(builder)
            return builder.build()
        }

        fun <C, T> caseBuilder(type: Class<T>, value: C): SimpleCaseBuilder<C, T>

        fun <C, T> caseBuilder(type: Class<T>, expression: Expression<C>): SimpleCaseBuilder<C, T>

        fun <T> caseBuilder(type: Class<T>): CaseBuilder<T>
    }

    companion object {

        @JvmStatic
        fun <N> constant(value: N): NumericExpression<N>
            where N : Number, N : Comparable<N> = Constants.number(value)

        @JvmStatic
        fun constant(value: String): StringExpression = Constants.string(value)

        /**
         * Global expression for row count across tables
         *
         * @return The row count across tables
         *
         * @see count The count of id of a specific table
         */
        @JvmStatic
        fun rowCount(): NumericExpression<Long> = RowCounts.INSTANCE

        @JvmStatic
        fun string(): StringFactory = ExpressionFactories.of(StringFactory::class.java)

        @JvmStatic
        fun numeric(): NumericFactory = ExpressionFactories.of(NumericFactory::class.java)

        @JvmStatic
        fun comparable(): ComparableFactory = ExpressionFactories.of(ComparableFactory::class.java)

        @JvmStatic
        fun date(): DateFactory = ExpressionFactories.of(DateFactory::class.java)

        @JvmStatic
        fun temporal(): TemporalFactory = ExpressionFactories.of(TemporalFactory::class.java)

        @JvmStatic
        fun any(): AnyFactory = ExpressionFactories.of(AnyFactory::class.java)

        @JvmStatic
        fun value(value: String): StringExpression = Literals.string(value)

        @JvmStatic
        fun <N> value(value: N): NumericExpression<N>
            where N : Number, N : Comparable<N> = Literals.number(value)

        @JvmStatic
        fun <T> value(value: T): DateExpression<T>
            where T : Date, T : Comparable<Date> = Literals.date(value)

        @JvmStatic
        fun <T> value(value: T): TemporalExpression<T>
            where T : Temporal, T : Comparable<*> = Literals.temporal(value)

        @JvmStatic
        fun <T : Comparable<*>> value(value: T): ComparableExpression<T> = Literals.comparable(value)

        @JvmStatic
        fun <T> value(value: T): Expression<T> = Literals.any(value)

        @JvmStatic
        fun <T> nullValue(type: Class<T>): Expression<T> = NullExpression(type)

        @JvmStatic
        fun <T1, T2> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>
        ): Expression<Tuple2<T1, T2>> = Tuples.Expr2(expr1, expr2)

        @JvmStatic
        fun <T1, T2, T3> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>
        ): Expression<Tuple3<T1, T2, T3>> = Tuples.Expr3(expr1, expr2, expr3)

        @JvmStatic
        fun <T1, T2, T3, T4> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>
        ): Expression<Tuple4<T1, T2, T3, T4>> = Tuples.Expr4(expr1, expr2, expr3, expr4)

        @JvmStatic
        fun <T1, T2, T3, T4, T5> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>,
            expr5: Expression<T5>
        ): Expression<Tuple5<T1, T2, T3, T4, T5>> = Tuples.Expr5(expr1, expr2, expr3, expr4, expr5)

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>,
            expr5: Expression<T5>,
            expr6: Expression<T6>
        ): Expression<Tuple6<T1, T2, T3, T4, T5, T6>> = Tuples.Expr6(expr1, expr2, expr3, expr4, expr5, expr6)

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>,
            expr5: Expression<T5>,
            expr6: Expression<T6>,
            expr7: Expression<T7>
        ): Expression<Tuple7<T1, T2, T3, T4, T5, T6, T7>> = Tuples.Expr7(expr1, expr2, expr3, expr4, expr5, expr6, expr7)

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7, T8> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>,
            expr5: Expression<T5>,
            expr6: Expression<T6>,
            expr7: Expression<T7>,
            expr8: Expression<T8>
        ): Expression<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> = Tuples.Expr8(expr1, expr2, expr3, expr4, expr5, expr6, expr7, expr8)

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> tuple(
            expr1: Expression<T1>,
            expr2: Expression<T2>,
            expr3: Expression<T3>,
            expr4: Expression<T4>,
            expr5: Expression<T5>,
            expr6: Expression<T6>,
            expr7: Expression<T7>,
            expr8: Expression<T8>,
            expr9: Expression<T9>
        ): Expression<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> = Tuples.Expr9(expr1, expr2, expr3, expr4, expr5, expr6, expr7, expr8, expr9)
    }
}
