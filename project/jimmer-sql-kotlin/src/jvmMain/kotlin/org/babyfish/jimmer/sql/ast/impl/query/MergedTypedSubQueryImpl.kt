package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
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
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.time.LocalDateTime
import java.time.temporal.Temporal
import java.util.Date

open class MergedTypedSubQueryImpl<R> internal constructor(
    private val sqlClient: JSqlClientImplementor,
    private val operator: String,
    queries: Array<out TypedSubQuery<R>>
) : AbstractExpression<R>(), TypedSubQuery<R>, TypedQueryImplementor {

    private val queries: Array<TypedQueryImplementor> =
        Array(queries.size) { queries[it] as TypedQueryImplementor }

    private val selections: List<Selection<*>> = mergedSelections(this.queries)

    @Suppress("UNCHECKED_CAST")
    override val type: Class<R>
        get() = (queries[0] as ExpressionImplementor<R>).type

    override fun accept(visitor: AstVisitor) {
        for (query in queries) {
            query.accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        builder.enter('?' + operator + '?')
        for (i in queries.indices) {
            val query = queries[i]
            builder.separator()
            val wrap = query.requiresSubQueryInMergedOperand(builder)
            if (wrap) {
                builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            }
            query.renderTo(builder)
            if (wrap) {
                builder.leave()
            }
        }
        builder.leave()
        builder.leave()
    }

    override fun determineHasVirtualPredicate(): Boolean {
        for (query in queries) {
            if (hasVirtualPredicate(query)) {
                return true
            }
        }
        return false
    }

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        for (query in queries) {
            ctx.resolveVirtualPredicate(query)
        }
        return this
    }

    override fun precedence(): Int = 0

    override fun getSelections(): List<Selection<*>> = selections

    override fun getSqlClient(): JSqlClientImplementor = sqlClient

    override fun all(): Expression<R> = SubQueryFunctionExpression.All(this)

    override fun any(): Expression<R> = SubQueryFunctionExpression.Any(this)

    override fun exists(): Predicate = ExistsPredicate.of(this, false)

    override fun notExists(): Predicate = ExistsPredicate.of(this, true)

    internal class Str(
        sqlClient: JSqlClientImplementor,
        operator: String,
        queries: Array<TypedSubQuery<String>>
    ) : MergedTypedSubQueryImpl<String>(sqlClient, operator, queries),
        TypedSubQuery.Str,
        StringExpressionImplementor {
        public override val type: Class<String>
            get() = String::class.java
    }

    private class Num<N>(
        sqlClient: JSqlClientImplementor,
        operator: String,
        queries: Array<TypedSubQuery<N>>
    ) : MergedTypedSubQueryImpl<N>(sqlClient, operator, queries),
        TypedSubQuery.Num<N>,
        NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    private class Cmp<T : Comparable<*>>(
        sqlClient: JSqlClientImplementor,
        operator: String,
        queries: Array<TypedSubQuery<T>>
    ) : MergedTypedSubQueryImpl<T>(sqlClient, operator, queries),
        TypedSubQuery.Cmp<T>,
        ComparableExpressionImplementor<T>

    private class Dt<T : Date>(
        sqlClient: JSqlClientImplementor,
        operator: String,
        queries: Array<TypedSubQuery<T>>
    ) : MergedTypedSubQueryImpl<T>(sqlClient, operator, queries),
        TypedSubQuery.Dt<T>,
        DateExpressionImplementor<T>

    private class Tp<T>(
        sqlClient: JSqlClientImplementor,
        operator: String,
        queries: Array<TypedSubQuery<T>>
    ) : MergedTypedSubQueryImpl<T>(sqlClient, operator, queries),
        TypedSubQuery.Tp<T>,
        TemporalExpressionImplementor<T>
        where T : Temporal, T : Comparable<*>

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <R> of(operator: String, vararg queries: TypedSubQuery<R>): TypedSubQuery<R> {
            if (queries.isEmpty()) {
                throw IllegalArgumentException("No queries are specified")
            }
            val sqlClient = (queries[0] as TypedQueryImplementor).getSqlClient()
            return of(sqlClient, operator, *queries)
        }

        @JvmStatic
        @SafeVarargs
        @Suppress("UNCHECKED_CAST")
        fun <R> of(
            sqlClient: JSqlClientImplementor,
            operator: String,
            vararg queries: TypedSubQuery<R>
        ): TypedSubQuery<R> {
            return when (queries.size) {
                0 -> throw IllegalArgumentException("No queries are specified")
                1 -> queries[0]
                else -> {
                    val type = (queries[0] as ExpressionImplementor<*>).type
                    if (type == String::class.java) {
                        Str(
                            sqlClient,
                            operator,
                            queries as Array<TypedSubQuery<String>>
                        ) as TypedSubQuery<R>
                    } else if (Number::class.java.isAssignableFrom(type)) {
                        Num<Int>(
                            sqlClient,
                            operator,
                            queries as Array<TypedSubQuery<Int>>
                        ) as TypedSubQuery<R>
                    } else if (Date::class.java.isAssignableFrom(type)) {
                        Dt<Date>(
                            sqlClient,
                            operator,
                            queries as Array<TypedSubQuery<Date>>
                        ) as TypedSubQuery<R>
                    } else if (Temporal::class.java.isAssignableFrom(type)) {
                        Tp<LocalDateTime>(
                            sqlClient,
                            operator,
                            queries as Array<TypedSubQuery<LocalDateTime>>
                        ) as TypedSubQuery<R>
                    } else if (Comparable::class.java.isAssignableFrom(type)) {
                        Cmp<String>(
                            sqlClient,
                            operator,
                            queries as Array<TypedSubQuery<String>>
                        ) as TypedSubQuery<R>
                    } else {
                        MergedTypedSubQueryImpl(sqlClient, operator, queries)
                    }
                }
            }
        }

        private fun mergedSelections(queries: Array<TypedQueryImplementor>): List<Selection<*>> {
            val selections = queries[0].getSelections()
            val size = selections.size
            for (i in queries.indices) {
                val otherSelections = queries[i].getSelections()
                if (size != otherSelections.size) {
                    throw IllegalArgumentException(
                        "Cannot merged sub queries with different selections"
                    )
                }
                for (index in 0 until size) {
                    if (!isSameType(selections[index], otherSelections[index])) {
                        throw IllegalArgumentException(
                            "Cannot merged sub queries with different selections"
                        )
                    }
                }
            }
            return selections
        }

        private fun isSameType(a: Selection<*>, b: Selection<*>): Boolean {
            if (a is Table<*> && b is Table<*>) {
                return a.immutableType == b.immutableType
            }
            if (a is Expression<*> && b is Expression<*>) {
                return (a as ExpressionImplementor<*>).type == (b as ExpressionImplementor<*>).type
            }
            return false
        }
    }
}
