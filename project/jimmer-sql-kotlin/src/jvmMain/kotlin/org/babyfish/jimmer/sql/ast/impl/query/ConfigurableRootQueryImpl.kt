package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.Slice
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.PageFactory
import org.babyfish.jimmer.sql.ast.query.TypedRootQuery
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.Selectors
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.Objects
import java.util.function.BiFunction
import java.util.function.Consumer
import java.util.function.Function
import java.util.stream.Stream

open class ConfigurableRootQueryImpl<T : TableLike<*>, R> internal constructor(
    data: TypedQueryData,
    baseQuery: MutableRootQueryImpl<T>
) : AbstractConfigurableTypedQueryImpl(data, baseQuery),
    ConfigurableRootQuery<T, R>,
    TypedRootQueryImplementor<R> {

    @Suppress("UNCHECKED_CAST")
    override val mutableQuery: MutableRootQueryImpl<T>
        get() = super.mutableQuery as MutableRootQueryImpl<T>

    override fun fetchUnlimitedCount(con: Connection?): Long {
        if (mutableQuery.getTable<TableLike<*>>() is BaseTable || mutableQuery.isGroupByClauseUsed()) {
            return simpleCount(con)
        }
        return super<ConfigurableRootQuery<T, R>>.fetchUnlimitedCount(con)
    }

    override fun exists(con: Connection?): Boolean {
        if (mutableQuery.getTable<TableLike<*>>() is BaseTable) {
            return (limit(1) as ConfigurableRootQueryImpl<*, *>).simpleExists(con)
        }
        return super<ConfigurableRootQuery<T, R>>.exists(con)
    }

    override fun <P> fetchPage(
        pageIndex: Int,
        pageSize: Int,
        con: Connection?,
        pageFactory: PageFactory<R, P>
    ): P {
        if (pageSize == 0 || pageSize == -1 || pageSize == Int.MAX_VALUE) {
            if (LOGGER.isInfoEnabled) {
                LOGGER.info(
                    "For meaningless pageSize {}, avoid pagination and fetch all rows directly",
                    pageSize
                )
            }
            val rows = execute(con)
            return pageFactory.create(
                rows,
                rows.size.toLong(),
                PageSource.of(0, Int.MAX_VALUE, mutableQuery)
            )
        }
        if (pageIndex < 0) {
            LOGGER.info("pageIndex is negative, returns empty list directly")
            return pageFactory.create(
                Collections.emptyList(),
                0,
                PageSource.of(0, pageSize, mutableQuery)
            )
        }

        val offset = pageIndex.toLong() * pageSize
        if (offset > Long.MAX_VALUE - pageSize) {
            throw IllegalArgumentException("offset is too big")
        }
        val total = fetchUnlimitedCount(con)
        if (offset >= total) {
            if (LOGGER.isInfoEnabled) {
                LOGGER.info(
                    "pageIndex(starts from 0) is {} but the total page count is {}, " +
                        "returns empty list directly",
                    pageIndex,
                    (total + pageSize - 1) / pageSize
                )
            }
            return pageFactory.create(
                Collections.emptyList(),
                total,
                PageSource.of(pageIndex, pageSize, mutableQuery)
            )
        }

        var reversedQuery: ConfigurableRootQuery<*, R>? = null
        val reverseSortOptimization = data.reverseSortOptimizationEnabled
            ?: getSqlClient().isReverseSortOptimizationEnabled
        if (reverseSortOptimization && offset + pageSize / 2 > total / 2) {
            LOGGER.info("Enable reverse sorting optimization, all sorting behaviors will be reversed")
            reversedQuery = reverseSorting()
        }

        val rows: List<R>
        if (reversedQuery != null) {
            var limit: Int
            var reversedOffset: Long = (total - offset - pageSize).toInt().toLong()
            if (reversedOffset < 0) {
                limit = pageSize + reversedOffset.toInt()
                reversedOffset = 0
            } else {
                limit = pageSize
            }
            rows = reversedQuery
                .limit(limit, reversedOffset)
                .execute(con)
            Collections.reverse(rows)
        } else {
            rows = limit(pageSize, offset).execute(con)
        }
        return pageFactory.create(
            rows,
            total,
            PageSource.of(pageIndex, pageSize, mutableQuery)
        )
    }

    override fun fetchSlice(limit: Int, offset: Int, con: Connection?): Slice<R> {
        if (limit < 1) {
            throw IllegalArgumentException("limit cannot be less than 1")
        }
        if (offset < 0) {
            throw IllegalArgumentException("offset cannot be less than 0")
        }
        val rows = limit(limit + 1).offset(offset.toLong()).execute(con)
        if (rows.size <= limit) {
            return Slice(rows, offset == 0, true)
        }
        return Slice(rows.subList(0, rows.size - 1), offset == 0, false)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <X> reselect(
        block: BiFunction<MutableRootQuery<T>, T, ConfigurableRootQuery<T, X>>
    ): ConfigurableRootQuery<T, X> {
        if (data.oldSelections != null) {
            throw IllegalStateException("The current query has been reselected, it cannot be reselect again")
        }
        val baseQuery = mutableQuery
        if (baseQuery.isGroupByClauseUsed()) {
            throw IllegalStateException("The current query uses group by clause, it cannot be reselected")
        }

        val astContext = AstContext(baseQuery.sqlClient)
        val visitor = ReselectValidator(astContext)
        astContext.pushStatement(baseQuery)
        try {
            for (selection in data.selections) {
                Ast.from(selection, visitor.astContext).accept(visitor)
            }
        } finally {
            astContext.popStatement()
        }
        val reselected = block.apply(
            baseQuery,
            baseQuery.getTable()
        )
        val selections = (reselected as ConfigurableRootQueryImpl<T, X>).data.selections
        return ConfigurableRootQueryImpl(
            data.reselect(selections, null),
            baseQuery
        )
    }

    override fun distinct(): ConfigurableRootQuery<T, R> {
        val data = data
        if (data.distinct) {
            return this
        }
        return ConfigurableRootQueryImpl(
            data.distinct(),
            mutableQuery
        )
    }

    override fun limit(limit: Int): ConfigurableRootQuery<T, R> = limitImpl(limit, null)

    override fun offset(offset: Long): ConfigurableRootQuery<T, R> = limitImpl(null, offset)

    override fun limit(limit: Int, offset: Long): ConfigurableRootQuery<T, R> = limitImpl(limit, offset)

    private fun limitImpl(limit: Int?, offset: Long?): ConfigurableRootQuery<T, R> {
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
            throw IllegalArgumentException("'offsetValue' can not be less than 0")
        }
        return ConfigurableRootQueryImpl(
            data.limit(newLimit, newOffset),
            mutableQuery
        )
    }

    override fun withoutSortingAndPaging(): ConfigurableRootQuery<T, R> {
        val data = data
        if (data.withoutSortingAndPaging) {
            return this
        }
        return ConfigurableRootQueryImpl(
            data.withoutSortingAndPaging(),
            mutableQuery
        )
    }

    override fun reverseSorting(): ConfigurableRootQuery<T, R>? {
        val data = data
        if (data.reverseSorting) {
            return this
        }
        val reverseSortOptimizationEnabled = data.reverseSortOptimizationEnabled
            ?: getSqlClient().isReverseSortOptimizationEnabled
        if (!reverseSortOptimizationEnabled) {
            return this
        }
        if (mutableQuery.orders.isEmpty()) {
            return null
        }
        return ConfigurableRootQueryImpl(
            data.reverseSorting(),
            mutableQuery
        )
    }

    override fun setReverseSortOptimizationEnabled(enabled: Boolean): ConfigurableRootQuery<T, R> {
        val data = data
        if (Objects.equals(data.reverseSortOptimizationEnabled, enabled)) {
            return this
        }
        return ConfigurableRootQueryImpl(
            data.reverseSortOptimizationEnabled(enabled),
            mutableQuery
        )
    }

    override fun forUpdate(forUpdate: Boolean): ConfigurableRootQuery<T, R> {
        if (forUpdate) {
            return forUpdate(LockMode.UPDATE, LockWait.DEFAULT)
        }
        val data = data
        if (data.forUpdate == null) {
            return this
        }
        return ConfigurableRootQueryImpl(
            data.forUpdate(null),
            mutableQuery
        )
    }

    override fun forUpdate(lockMode: LockMode, lockWait: LockWait): ConfigurableRootQuery<T, R> {
        val data = data
        val forUpdate = ForUpdate(lockMode, lockWait)
        if (Objects.equals(data.forUpdate, forUpdate)) {
            return this
        }
        return ConfigurableRootQueryImpl(
            data.forUpdate(forUpdate),
            mutableQuery
        )
    }

    override fun hint(hint: String?): ConfigurableRootQuery<T, R> {
        val data = data
        return ConfigurableRootQueryImpl(
            data.hint(hint),
            mutableQuery
        )
    }

    override fun execute(con: Connection?): List<R> {
        return mutableQuery
            .sqlClient
            .getSlaveConnectionManager(data.forUpdate != null)
            .execute(con) { executeImpl(it) }
    }

    private fun simpleCount(con: Connection?): Long {
        return mutableQuery
            .sqlClient
            .getSlaveConnectionManager(data.forUpdate != null)
            .execute(con) { simpleCountImpl(it) }
    }

    private fun simpleCountImpl(con: Connection?): Long {
        val data = data
        val sqlClient = mutableQuery.sqlClient
        val sqlResult = preExecute(
            sqlClient,
            QueryRenderMode.WITHOUT_SORTING_AND_PAGING
        )
        val rows = Selectors.select<Any>(
            sqlClient,
            con,
            "select count(1) from (" + sqlResult._1 + ") tb_simple_count__",
            sqlResult._2,
            sqlResult._3,
            Collections.singletonList(Expression.rowCount()),
            null,
            mutableQuery.purpose,
            data.jdbcOptions,
            data.forUpdate != null
        )
        return rows[0] as Long
    }

    private fun simpleExists(con: Connection?): Boolean {
        return mutableQuery
            .sqlClient
            .getSlaveConnectionManager(data.forUpdate != null)
            .execute(con) { simpleExistsImpl(it) }
    }

    private fun simpleExistsImpl(con: Connection?): Boolean {
        val data = data
        val sqlClient = mutableQuery.sqlClient
        val sqlResult = preExecute(
            sqlClient,
            QueryRenderMode.WITHOUT_NESTED_BASE_TABLE_SORTING_AND_PAGING
        )
        val rows = Selectors.select<Any>(
            sqlClient,
            con,
            "select 1 from (" + sqlResult._1 + ") tb_simple_exists__",
            sqlResult._2,
            sqlResult._3,
            Collections.singletonList(Expression.rowCount()),
            null,
            mutableQuery.purpose,
            data.jdbcOptions,
            getForUpdate() != null
        )
        return rows.isNotEmpty()
    }

    private fun executeImpl(con: Connection?): List<R> {
        val data = data
        if (data.limit == 0) {
            return Collections.emptyList()
        }
        val sqlClient = mutableQuery.sqlClient
        val sqlResult = preExecute(sqlClient)
        return Selectors.select(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            data.selections,
            data.tupleCreator,
            mutableQuery.purpose,
            data.jdbcOptions,
            data.forUpdate != null
        )
    }

    override fun stream(con: Connection?): Stream<R> {
        val data = data
        if (data.limit == 0) {
            return Stream.empty()
        }
        val sqlClient = mutableQuery.sqlClient
        val sqlResult = preExecute(sqlClient)
        return Selectors.stream(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            data.selections,
            data.tupleCreator,
            mutableQuery.purpose,
            data.jdbcOptions,
            data.forUpdate != null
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
        val data = data
        if (data.limit == 0) {
            return
        }
        val sqlClient = mutableQuery.sqlClient
        val finalBatchSize = nonNull(
            sqlClient.dialect.getForEachBatchSize(),
            if (batchSize > 0) batchSize else sqlClient.defaultBatchSize
        )
        sqlClient.getSlaveConnectionManager(data.forUpdate != null).execute(con) { newConn ->
            forEachImpl(newConn, finalBatchSize, consumer)
        }
    }

    private fun forEachImpl(con: Connection?, batchSize: Int, consumer: Consumer<R>) {
        val sqlClient = mutableQuery.sqlClient
        val sqlResult = preExecute(sqlClient)
        Selectors.forEach(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            data.selections,
            data.tupleCreator,
            mutableQuery.purpose,
            batchSize,
            consumer,
            getForUpdate() != null
        )
    }

    private fun preExecute(sqlClient: JSqlClientImplementor): Tuple3<String, List<Any?>, List<Int>?> =
        preExecute(sqlClient, QueryRenderMode.NORMAL)

    private fun preExecute(
        sqlClient: JSqlClientImplementor,
        mode: QueryRenderMode
    ): Tuple3<String, List<Any?>, List<Int>?> {
        val astContext = AstContext(sqlClient, mode)
        val builder = SqlBuilder(astContext)
        val analyzer = QueryAnalyzer(astContext, this)
        if (!mutableQuery.isFrozen()) {
            applyVirtualPredicates(astContext)
            mutableQuery.applyGlobalFilters(
                astContext,
                mutableQuery.context.filterLevel,
                data.selections,
                analyzer.analyzeJoinRequirements()
            )
        }
        builder.setQueryAnalysis(analyzer.analyze())
        renderTo(builder)
        return builder.build()
    }

    override fun getForUpdate(): ForUpdate? = data.forUpdate

    override fun withLimit(limit: Int): TypedRootQuery<R> {
        if (data.limit == Int.MAX_VALUE) {
            return limit(limit)
        }
        return this
    }

    private class ReselectValidator(astContext: AstContext) : AstVisitor(astContext) {

        override fun visitSubQuery(subQuery: TypedSubQuery<*>): Boolean = false

        override fun visitAggregation(functionName: String, expression: Expression<*>, prefix: String?) {
            throw IllegalStateException(
                "The current query uses aggregation function in select clause, it cannot be reselected"
            )
        }
    }

    companion object {

        private val LOGGER = LoggerFactory.getLogger(ConfigurableRootQueryImpl::class.java)

        private fun nonNull(a: Int?, b: Int): Int = a ?: b
    }
}
