package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.fetcher.impl.FetcherUtil
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.util.ArrayList
import java.util.NoSuchElementException
import java.util.Spliterator
import java.util.Spliterators
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Consumer
import java.util.stream.Stream
import java.util.stream.StreamSupport

object Selectors {

    private val CURSOR_ID_SEQUENCE = AtomicLong()

    @JvmStatic
    fun <R> select(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
    ): List<R> =
        select(
            sqlClient,
            con,
            sql,
            variables,
            variablePositions,
            selections,
            tupleCreator,
            purpose,
            JdbcOptions.EMPTY
        )

    @JvmStatic
    fun <R> select(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        jdbcOptions: JdbcOptions,
    ): List<R> {
        val effectiveJdbcOptions = effectiveJdbcOptions(sqlClient, jdbcOptions)
        val rows: List<R> = sqlClient.executor.execute(
            Executor.Args<List<R>>(
                sqlClient,
                con,
                sql,
                variables,
                variablePositions,
                purpose,
                null,
                null
            ) { stmt, _ ->
                applyJdbcOptions(stmt, effectiveJdbcOptions)
                val reader = Readers.createReader(sqlClient, selections, tupleCreator)
                Internal.usingSqlDraftContext<List<R>> { draftCtx ->
                    val ctx = Reader.Context(draftCtx, sqlClient)
                    stmt.executeQuery().use { resultSet ->
                        readAll<R>(resultSet, reader, ctx)
                    }
                }
            }
        )
        FetcherUtil.fetch(sqlClient, con, selections, tupleCreator, rows)
        return rows
    }

    @JvmStatic
    fun <R> stream(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        jdbcOptions: JdbcOptions,
        forUpdate: Boolean,
    ): Stream<R> {
        validateStreamSelections(sqlClient, selections)
        val connectionManager = sqlClient.getSlaveConnectionManager(forUpdate)
        return stream(
            sqlClient,
            connectionManager,
            con,
            sql,
            variables,
            variablePositions,
            selections,
            tupleCreator,
            purpose,
            jdbcOptions,
            null,
            null
        )
    }

    @JvmStatic
    fun <R> stream(
        sqlClient: JSqlClientImplementor,
        connectionManager: ConnectionManager,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        jdbcOptions: JdbcOptions,
        beforeClose: Runnable?,
        connectionValidator: Consumer<Connection>?,
    ): Stream<R> {
        validateStreamSelections(sqlClient, selections)
        val effectiveJdbcOptions = effectiveJdbcOptions(sqlClient, jdbcOptions)
        var args: Executor.Args<Any?> = Executor.Args(
            sqlClient,
            null,
            sql,
            variables,
            variablePositions,
            purpose,
            null,
            null
        ) { _, _ -> null }
        var scope: ConnectionManager.ConnectionScope? = null
        var stmt: PreparedStatement? = null
        var rs: ResultSet? = null
        val cursorId = CURSOR_ID_SEQUENCE.incrementAndGet()
        try {
            val openedScope = connectionManager.open(con)
            scope = openedScope
            if (connectionValidator != null) {
                connectionValidator.accept(openedScope.connection())
            }
            args = Executor.Args(
                sqlClient,
                openedScope.connection(),
                sql,
                variables,
                variablePositions,
                purpose,
                null,
                null
            ) { _, _ -> null }
            val preparedStatement = openedScope.connection().prepareStatement(sql)
            stmt = preparedStatement
            DefaultExecutor.setParameters(preparedStatement, variables, sqlClient)
            applyJdbcOptions(preparedStatement, effectiveJdbcOptions)
            sqlClient.executor.openCursor(
                cursorId,
                sql,
                variables,
                variablePositions,
                purpose,
                args.ctx,
                sqlClient
            )
            val resultSet = preparedStatement.executeQuery()
            rs = resultSet
            val reader = Readers.createReader(sqlClient, selections, tupleCreator)
            val draftContext = DraftContext(null)
            val readerContext = Reader.Context(draftContext, sqlClient)
            return createStream(
                sqlClient,
                args,
                cursorId,
                resultSet,
                preparedStatement,
                openedScope,
                reader,
                readerContext,
                draftContext,
                selections,
                tupleCreator,
                beforeClose
            )
        } catch (ex: Exception) {
            closeQuietly(rs)
            closeQuietly(stmt)
            closeQuietly(scope)
            throw DefaultExecutor.translate(args, ex)
        }
    }

    @JvmStatic
    fun <R> select(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        forUpdate: Boolean,
    ): List<R> =
        select(
            sqlClient,
            con,
            sql,
            variables,
            variablePositions,
            selections,
            tupleCreator,
            purpose,
            JdbcOptions.EMPTY,
            forUpdate
        )

    @JvmStatic
    fun <R> select(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        jdbcOptions: JdbcOptions,
        forUpdate: Boolean,
    ): List<R> =
        sqlClient.getSlaveConnectionManager(forUpdate).execute<List<R>>(con) { conn ->
            select(
                sqlClient,
                conn,
                sql,
                variables,
                variablePositions,
                selections,
                tupleCreator,
                purpose,
                jdbcOptions
            )
        }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun <R> forEach(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        batchSize: Int,
        consumer: Consumer<R>,
    ) {
        val executor = sqlClient.executor
        val cursorId = CURSOR_ID_SEQUENCE.incrementAndGet()
        val args = Executor.Args<Any?>(
            sqlClient,
            con,
            sql,
            variables,
            variablePositions,
            purpose,
            null,
            SqlFunction<PreparedStatement, Any?> { stmt, _ ->
                val reader = Readers.createReader(sqlClient, selections, tupleCreator)
                Internal.usingSqlDraftContext<Any?> { draftContext ->
                    val ctx = Reader.Context(draftContext, sqlClient)
                    val results = ArrayList<R>()
                    stmt.setFetchSize(batchSize)
                    stmt.executeQuery().use { resultSet ->
                        while (resultSet.next()) {
                            results.add(reader.read(resultSet, ctx) as R)
                            ctx.resetCol()
                            if (results.size >= batchSize) {
                                FetcherUtil.fetch(sqlClient, con, selections, tupleCreator, results)
                                for (result in results) {
                                    consumer.accept(result)
                                }
                                results.clear()
                            }
                        }
                    }
                    FetcherUtil.fetch(sqlClient, con, selections, tupleCreator, results)
                    for (result in results) {
                        consumer.accept(result)
                    }
                    null
                }
            },
            cursorId
        )
        executor.openCursor(cursorId, sql, variables, variablePositions, purpose, args.ctx, sqlClient)
        val oldCursorId = Cursors.setCurrentCursorId(cursorId)
        try {
            executor.execute(args)
        } finally {
            Cursors.setCurrentCursorId(oldCursorId)
        }
    }

    @Suppress("UNCHECKED_CAST")
    @Throws(SQLException::class)
    private fun <R> readAll(resultSet: ResultSet, reader: Reader<*>, ctx: Reader.Context): List<R> {
        val results = ArrayList<R>()
        while (resultSet.next()) {
            results.add(reader.read(resultSet, ctx) as R)
            ctx.resetCol()
        }
        return results
    }

    private fun validateStreamSelections(
        sqlClient: JSqlClientImplementor,
        selections: List<Selection<*>>,
    ) {
        if (FetcherUtil.hasPostFetchColumns(sqlClient, selections)) {
            throw UnsupportedOperationException(
                "Streaming does not support fetcher selections that require post-fetch; " +
                    "use selections that can be read from the root JDBC result set"
            )
        }
    }

    private fun effectiveJdbcOptions(
        sqlClient: JSqlClientImplementor,
        jdbcOptions: JdbcOptions,
    ): JdbcOptions {
        val fetchSize = jdbcOptions.fetchSize ?: sqlClient.defaultJdbcFetchSize
        val queryTimeout = jdbcOptions.queryTimeout ?: sqlClient.defaultJdbcQueryTimeout
        return JdbcOptions.of(fetchSize, queryTimeout)
    }

    @Throws(SQLException::class)
    private fun applyJdbcOptions(stmt: PreparedStatement, jdbcOptions: JdbcOptions) {
        val fetchSize = jdbcOptions.fetchSize
        if (fetchSize != null) {
            stmt.setFetchSize(fetchSize)
        }
        val queryTimeout = jdbcOptions.queryTimeout
        if (queryTimeout != null) {
            stmt.setQueryTimeout(queryTimeout)
        }
    }

    private fun <R> createStream(
        sqlClient: JSqlClientImplementor,
        args: Executor.Args<*>,
        cursorId: Long,
        resultSet: ResultSet,
        stmt: PreparedStatement,
        scope: ConnectionManager.ConnectionScope,
        reader: Reader<*>,
        readerContext: Reader.Context,
        draftContext: DraftContext,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        beforeClose: Runnable?,
    ): Stream<R> {
        val closer = JdbcResourceCloser(
            sqlClient,
            cursorId,
            resultSet,
            stmt,
            scope,
            draftContext,
            beforeClose
        )
        val iterator = object : Iterator<R> {

            private var loaded = false

            private var nextExists = false

            override fun hasNext(): Boolean {
                if (!loaded) {
                    try {
                        nextExists = resultSet.next()
                        loaded = true
                        if (!nextExists) {
                            closer.close()
                        }
                    } catch (ex: SQLException) {
                        closer.closeSilently(false)
                        throw DefaultExecutor.translate(args, ex)
                    }
                }
                return nextExists
            }

            @Suppress("UNCHECKED_CAST")
            override fun next(): R {
                if (!hasNext()) {
                    throw NoSuchElementException()
                }
                loaded = false
                try {
                    val row = reader.read(resultSet, readerContext)
                    readerContext.resetCol()
                    return FetcherUtil.convert(selections, tupleCreator, row) as R
                } catch (ex: SQLException) {
                    closer.closeSilently(false)
                    throw DefaultExecutor.translate(args, ex)
                } catch (ex: RuntimeException) {
                    closer.closeSilently(false)
                    throw ex
                }
            }
        }
        val spliterator: Spliterator<R> = Spliterators.spliteratorUnknownSize(iterator, Spliterator.ORDERED)
        return StreamSupport.stream(spliterator, false).onClose { closer.close() }
    }

    private fun closeQuietly(closeable: AutoCloseable?) {
        if (closeable == null) {
            return
        }
        try {
            closeable.close()
        } catch (ignored: Exception) {
        }
    }

    private class JdbcResourceCloser(
        private val sqlClient: JSqlClientImplementor,
        private val cursorId: Long,
        private val resultSet: ResultSet,
        private val stmt: PreparedStatement,
        private val scope: ConnectionManager.ConnectionScope,
        private val draftContext: DraftContext,
        private val beforeClose: Runnable?,
    ) {

        private var closed = false

        fun close() {
            close(true)
        }

        fun close(runBeforeClose: Boolean) {
            if (closed) {
                return
            }
            closed = true
            var runtimeException: RuntimeException? = null
            try {
                resultSet.close()
            } catch (ex: SQLException) {
                runtimeException = RuntimeException(ex)
            }
            try {
                stmt.close()
            } catch (ex: SQLException) {
                if (runtimeException == null) {
                    runtimeException = RuntimeException(ex)
                } else {
                    runtimeException.addSuppressed(ex)
                }
            }
            if (runBeforeClose && beforeClose != null) {
                try {
                    beforeClose.run()
                } catch (ex: RuntimeException) {
                    if (runtimeException == null) {
                        runtimeException = ex
                    } else {
                        runtimeException.addSuppressed(ex)
                    }
                }
            }
            try {
                scope.close()
            } catch (ex: RuntimeException) {
                if (runtimeException == null) {
                    runtimeException = ex
                } else {
                    runtimeException.addSuppressed(ex)
                }
            } finally {
                draftContext.dispose()
                sqlClient.executor.closeCursor(cursorId)
            }
            if (runtimeException != null) {
                throw runtimeException
            }
        }

        fun closeSilently(runBeforeClose: Boolean) {
            try {
                close(runBeforeClose)
            } catch (ignored: RuntimeException) {
            }
        }
    }

    @JvmStatic
    fun <R> forEach(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        selections: List<@JvmSuppressWildcards Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        purpose: ExecutionPurpose,
        batchSize: Int,
        consumer: Consumer<R>,
        forUpdate: Boolean,
    ) {
        sqlClient.getSlaveConnectionManager(forUpdate).execute<Any?>(con) { conn ->
            forEach(
                sqlClient,
                conn,
                sql,
                variables,
                variablePositions,
                selections,
                tupleCreator,
                purpose,
                batchSize,
                consumer
            )
            null
        }
    }
}
