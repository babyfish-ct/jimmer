package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ComparableExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.DateExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.ExistsPredicate
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.NumericExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.StringExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.SubQueryFunctionExpression
import org.babyfish.jimmer.sql.ast.impl.TemporalExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.TableTypeProvider
import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.time.LocalDateTime
import java.time.temporal.Temporal
import java.util.Date

open class ConfigurableSubQueryImpl<R> internal constructor(
    data: TypedQueryData,
    baseQuery: MutableSubQueryImpl
) : AbstractConfigurableTypedQueryImpl(data, baseQuery),
    ConfigurableSubQuery<R>,
    ExpressionImplementor<R> {

    override val type: Class<R> = resolveType(data.selections)

    @Suppress("UNCHECKED_CAST")
    override val mutableQuery: MutableSubQueryImpl
        get() = super.mutableQuery as MutableSubQueryImpl

    override fun limit(limit: Int): ConfigurableSubQuery<R> = limitImpl(limit, null)

    override fun offset(offset: Long): ConfigurableSubQuery<R> = limitImpl(null, offset)

    override fun limit(limit: Int, offset: Long): ConfigurableSubQuery<R> = limitImpl(limit, offset)

    private fun limitImpl(limit: Int?, offset: Long?): ConfigurableSubQuery<R> {
        val data = data
        val newLimit = limit ?: data.limit
        val newOffset = offset ?: data.offset
        if (data.limit == newLimit && data.offset == newOffset) {
            return this
        }
        if (newLimit < 0) {
            throw IllegalArgumentException("'limit' can not be less than 0")
        }
        if (newOffset < 0) {
            throw IllegalArgumentException("'offset' can not be less than 0")
        }
        return of<R>(
            data.limit(newLimit, newOffset),
            mutableQuery
        ) as ConfigurableSubQuery<R>
    }

    override fun distinct(): ConfigurableSubQuery<R> {
        val data = data
        if (data.distinct) {
            return this
        }
        return ConfigurableSubQueryImpl(data.distinct(), mutableQuery)
    }

    override fun hint(hint: String?): ConfigurableSubQuery<R> {
        val data = data
        return of<R>(
            data.hint(hint),
            mutableQuery
        ) as ConfigurableSubQuery<R>
    }

    override fun all(): Expression<R> = SubQueryFunctionExpression.All(this)

    override fun any(): Expression<R> = SubQueryFunctionExpression.Any(this)

    override fun exists(): Predicate = ExistsPredicate.of(this, false)

    override fun notExists(): Predicate = ExistsPredicate.of(this, true)

    override fun accept(visitor: AstVisitor) {
        bindParent(visitor)
        if (visitor.visitSubQuery(this)) {
            acceptImpl(visitor)
        }
    }

    protected override fun bindParent(visitor: AstVisitor) {
        mutableQuery.bindParent(visitor.astContext.statement)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val sqlBuilder = builder.assertSimple()
        sqlBuilder.usingQueryAnalysisIfAbsent(
            { QueryAnalyzer.analyze(sqlBuilder.astContext, this, false) },
            { renderWithCurrentQueryAnalysis(builder) }
        )
    }

    private fun renderWithCurrentQueryAnalysis(builder: AbstractSqlBuilder<*>) {
        builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        try {
            super.renderTo(builder)
        } finally {
            builder.leave()
        }
    }

    override fun precedence(): Int = 0

    private class Str(
        data: TypedQueryData,
        baseQuery: MutableSubQueryImpl
    ) : ConfigurableSubQueryImpl<String>(data, baseQuery), ConfigurableSubQuery.Str, StringExpressionImplementor {
        public override val type: Class<String>
            get() = String::class.java
    }

    private class Num<N>(
        data: TypedQueryData,
        baseQuery: MutableSubQueryImpl
    ) : ConfigurableSubQueryImpl<N>(data, baseQuery), ConfigurableSubQuery.Num<N>, NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class Cmp<T : Comparable<*>>(
        data: TypedQueryData,
        baseQuery: MutableSubQueryImpl
    ) : ConfigurableSubQueryImpl<T>(data, baseQuery), ConfigurableSubQuery.Cmp<T>, ComparableExpressionImplementor<T>

    private class Dt<T : Date>(
        data: TypedQueryData,
        baseQuery: MutableSubQueryImpl
    ) : ConfigurableSubQueryImpl<T>(data, baseQuery), ConfigurableSubQuery.Dt<T>, DateExpressionImplementor<T>

    private class Tp<T>(
        data: TypedQueryData,
        baseQuery: MutableSubQueryImpl
    ) : ConfigurableSubQueryImpl<T>(data, baseQuery), ConfigurableSubQuery.Tp<T>, TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    companion object {

        @JvmStatic
        fun <R> of(
            data: TypedQueryData,
            baseQuery: MutableSubQueryImpl
        ): TypedSubQuery<R> {
            if (data.selections.size == 1) {
                val selection = data.selections[0]
                if (selection is ExpressionImplementor<*>) {
                    val type = selection.type
                    if (type == String::class.java) {
                        return Str(data, baseQuery) as TypedSubQuery<R>
                    }
                    if (isPrimitiveNumberType(type)) {
                        return Num<Int>(data, baseQuery) as TypedSubQuery<R>
                    }
                    if (Number::class.java.isAssignableFrom(type)) {
                        return Num<Int>(data, baseQuery) as TypedSubQuery<R>
                    }
                    if (Date::class.java.isAssignableFrom(type)) {
                        return Dt<Date>(data, baseQuery) as TypedSubQuery<R>
                    }
                    if (Temporal::class.java.isAssignableFrom(type)) {
                        return Tp<LocalDateTime>(data, baseQuery) as TypedSubQuery<R>
                    }
                    if (Comparable::class.java.isAssignableFrom(type)) {
                        return Cmp<String>(data, baseQuery) as TypedSubQuery<R>
                    }
                }
            }
            return ConfigurableSubQueryImpl(data, baseQuery)
        }

        private fun isPrimitiveNumberType(type: Class<*>): Boolean =
            type.isPrimitive && type != Boolean::class.javaPrimitiveType && type != Char::class.javaPrimitiveType

        @Suppress("UNCHECKED_CAST")
        private fun <R> resolveType(selections: List<Selection<*>>): Class<R> {
            return when (selections.size) {
                1 -> {
                    val selection = selections[0]
                    if (selection is TableTypeProvider) {
                        selection.immutableType.javaClass as Class<R>
                    } else {
                        (selection as ExpressionImplementor<*>).type as Class<R>
                    }
                }
                2 -> Tuple2::class.java as Class<R>
                3 -> Tuple3::class.java as Class<R>
                4 -> Tuple4::class.java as Class<R>
                5 -> Tuple5::class.java as Class<R>
                6 -> Tuple6::class.java as Class<R>
                7 -> Tuple7::class.java as Class<R>
                8 -> Tuple8::class.java as Class<R>
                9 -> Tuple9::class.java as Class<R>
                else -> throw IllegalArgumentException("selection count must between 1 and 9")
            }
        }
    }
}
