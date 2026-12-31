package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.TableTypeProvider
import org.babyfish.jimmer.sql.ast.query.TypedRootQuery
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.Selectors
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TupleCreator
import java.sql.Connection
import java.util.ArrayList
import java.util.function.Consumer
import java.util.function.Function
import java.util.stream.Stream

open class MergedTypedRootQueryImpl<R> private constructor(
    @JvmField val sqlClient: JSqlClientImplementor,
    private val operator: String,
    queries: Array<out TypedRootQuery<R>>,
    private val jdbcOptions: JdbcOptions
) : TypedRootQueryImplementor<R>, TypedQueryImplementor {

    @JvmField
    protected val queries: Array<TypedRootQueryImplementor<*>>

    private val selections: List<Selection<*>>

    private val tupleCreator: TupleCreator<*>?

    private val forUpdate: ForUpdate?

    init {
        if (queries.size < 2) {
            throw IllegalArgumentException("`queries.length` must not be less than 2")
        }
        val queryArr = Array<TypedRootQueryImplementor<*>>(queries.size) {
            queries[it] as TypedRootQueryImplementor<*>
        }
        var selectionArr = queryArr[0].getSelections()
        var forUpdate = queryArr[0].getForUpdate()
        for (i in 1 until queryArr.size) {
            selectionArr = mergedSelections(
                queryArr[0].getSelections(),
                queryArr[i].getSelections()
            )
            forUpdate = ForUpdate.combine(forUpdate, queryArr[i].getForUpdate())
        }
        this.queries = queryArr
        this.selections = selectionArr
        this.tupleCreator = queryArr[0].getTupleCreator()
        this.forUpdate = forUpdate
    }

    override fun execute(con: Connection?): List<R> {
        return sqlClient
            .getSlaveConnectionManager(forUpdate != null)
            .execute(con) { executeImpl(it) }
    }

    private fun executeImpl(con: Connection?): List<R> {
        val sqlResult = preExecute(SqlBuilder(AstContext(sqlClient)))
        return Selectors.select(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            ExecutionPurpose.QUERY,
            jdbcOptions,
            forUpdate != null
        )
    }

    override fun stream(con: Connection?): Stream<R> {
        val sqlResult = preExecute(SqlBuilder(AstContext(sqlClient)))
        return Selectors.stream(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            ExecutionPurpose.QUERY,
            jdbcOptions,
            forUpdate != null
        )
    }

    override fun <X> map(con: Connection?, mapper: Function<R, X>): List<X> {
        val rows = execute(con)
        val mapped = ArrayList<X>(rows.size)
        for (row in rows) {
            mapped.add(mapper.apply(row))
        }
        return mapped
    }

    override fun forEach(con: Connection?, batchSize: Int, consumer: Consumer<R>) {
        val finalBatchSize = if (batchSize > 0) batchSize else sqlClient.defaultBatchSize
        sqlClient.getSlaveConnectionManager(forUpdate != null).execute(con) { newConn ->
            forEachImpl(newConn, finalBatchSize, consumer)
        }
    }

    private fun forEachImpl(con: Connection?, batchSize: Int, consumer: Consumer<R>) {
        val sqlResult = preExecute(SqlBuilder(AstContext(sqlClient)))
        Selectors.forEach(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            ExecutionPurpose.QUERY,
            batchSize,
            consumer,
            forUpdate != null
        )
    }

    private fun preExecute(builder: SqlBuilder): Tuple3<String, List<Any?>, List<Int>?> {
        builder.setQueryAnalysis(QueryAnalyzer.analyze(builder.astContext, this))
        renderTo(builder)
        return builder.build()
    }

    override fun accept(visitor: AstVisitor) {
        for (query in queries) {
            query.accept(visitor)
        }
    }

    override fun collectSelectionJoinRequirements(collector: TypedQueryImplementor.SelectionJoinRequirementCollector) {
        for (query in queries) {
            query.collectSelectionJoinRequirements(collector)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.enter('?' + operator + '?')
        for (i in queries.indices) {
            val query = queries[i]
            builder.separator()
            query.renderAsMergedOperand(builder, i == 0)
        }
        builder.leave()
    }

    override fun hasVirtualPredicate(): Boolean {
        for (query in queries) {
            if (query.hasVirtualPredicate()) {
                return true
            }
        }
        return false
    }

    override fun resolveVirtualPredicate(ctx: AstContext): Ast {
        for (i in queries.indices) {
            queries[i] = ctx.resolveVirtualPredicate(queries[i]) as TypedRootQueryImplementor<*>
        }
        return this
    }

    override fun getSelections(): List<Selection<*>> = selections

    override fun getSqlClient(): JSqlClientImplementor = sqlClient

    override fun getJdbcOptions(): JdbcOptions = jdbcOptions

    override fun getForUpdate(): ForUpdate? = null

    override fun withLimit(limit: Int): TypedRootQuery<R> = this

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <R> of(operator: String, vararg queries: TypedRootQuery<R>): TypedRootQuery<R> {
            return when (queries.size) {
                0 -> throw IllegalArgumentException("No queries are specified")
                1 -> queries[0]
                else -> MergedTypedRootQueryImpl(
                    (queries[0] as TypedQueryImplementor).getSqlClient(),
                    operator,
                    queries,
                    (queries[0] as TypedQueryImplementor).getJdbcOptions()
                )
            }
        }

        private fun mergedSelections(
            list1: List<Selection<*>>,
            list2: List<Selection<*>>
        ): List<Selection<*>> {
            if (list1.size != list2.size) {
                throw IllegalArgumentException(
                    "Cannot merged sub queries with different selections"
                )
            }
            val size = list1.size
            for (index in 0 until size) {
                if (!isSameType(list1[index], list2[index])) {
                    throw IllegalArgumentException(
                        "Cannot merged sub queries with different selections"
                    )
                }
            }
            return list1
        }

        private fun isSameType(a: Selection<*>, b: Selection<*>): Boolean {
            if (a is TableTypeProvider && b is TableTypeProvider) {
                return a.immutableType == b.immutableType
            }
            if (a is FetcherSelection<*> && b is FetcherSelection<*>) {
                return a.fetcher == b.fetcher
            }
            if (a is Expression<*> && b is Expression<*>) {
                return (a as ExpressionImplementor<*>).type == (b as ExpressionImplementor<*>).type
            }
            return false
        }
    }
}
