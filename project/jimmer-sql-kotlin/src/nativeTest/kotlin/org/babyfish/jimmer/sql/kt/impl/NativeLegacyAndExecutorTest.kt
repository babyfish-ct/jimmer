package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.View
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.db.*
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.kt.common.model.*
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.runtime.Cursors
import org.babyfish.jimmer.sql.runtime.DefaultExecutor
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.ConnectionManager
import kotlin.test.*

private class RecordingConnection : DbConnection {
    val preparedSql = mutableListOf<String>()
    var closed = false
    override fun createStatement(): DbStatement = error("not used")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement {
        preparedSql += sql
        return object : DbPreparedStatement {
            var lastIndex = 0
            var bound: Any? = null
            override fun bind(index: Int, value: Any?, type: DbType?) { lastIndex = index; bound = value }
            override fun addBatch() {}
            override fun clearParameters() {}
            override fun executeQuery(): DbResultSet = object : DbResultSet {
                private var index = -1
                override fun next(): Boolean = ++index < 1
                override fun get(index: Int): Any? = 1L
                override fun get(name: String): Any? = 1L
                override fun wasNull(): Boolean = false
                override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
                    override fun getColumnCount(): Int = 1
                    override fun getColumnLabel(index: Int): String = "c$index"
                    override fun getColumnType(index: Int): DbType = DbType.LONG
                }
                override fun close() {}
            }
            override fun executeUpdate(): Int = 1
            override fun executeBatch(): List<Int> = emptyList()
            override fun getGeneratedKeys(): DbResultSet = error("not used")
            override fun execute(sql: String): Boolean = true
            override fun executeUpdate(sql: String): Int = 1
            override fun close() {}
        }
    }
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) {}
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = false
    override fun close() { closed = true }
}

private class BookView(val book: CommonSqlBook) : View<CommonSqlBook> {
    override fun toEntity(): CommonSqlBook = book
}

class NativeLegacyAndExecutorTest {

    @Test
    fun testLegacySaveCommandAndBatchExecute() {
        val dbExecutor = SmileExecutor()
        val raw: SqlClient = SqlClient.newBuilder()
            .setConnectionProvider { DummyConnection() }
            .setExecutor(dbExecutor)
            .build()
        val book = CommonSqlBook {
            bookId = 1L
            bookName = "B"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        val simple = raw.saveCommand(book)
            .setMode(org.babyfish.jimmer.sql.ast.mutation.SaveMode.UPSERT)
            .execute()
        assertEquals(1, simple.totalAffectedRowCount)
        assertEquals(1, raw.save(book).totalAffectedRowCount)
        val batch = raw.saveEntities(listOf(book, book))
        assertEquals(2, batch.totalAffectedRowCount)
        assertEquals(2, batch.items.size)

        val fetcher = raw.let { Fetchers.of<CommonSqlBook>(org.babyfish.jimmer.meta.ImmutableType.get(CommonSqlBook::class)) }
        val metadata = DtoMetadata(BookView::class, fetcher, { BookView(it) })
        val viewResult = raw.saveCommand(book).execute(metadata)
        assertEquals(1L, viewResult.modifiedView.book.bookId)
    }

    @Test
    fun testDefaultExecutorAndCursorLifecycle() {
        val connection = RecordingConnection()
        val executor = DefaultExecutor()
        var boundValue: Any? = null
        val result = executor.execute(
            Executor.Args<Int>(
                sqlClient = null,
                con = connection,
                sql = "update t set v = ?",
                variables = listOf(42L),
                variablePositions = null,
                purpose = ExecutionPurpose.UPDATE,
                statementFactory = null,
                block = { stmt, _ -> stmt.executeUpdate() }
            )
        )
        assertEquals(1, result)
        assertEquals(listOf("update t set v = ?"), connection.preparedSql)

        executor.openCursor(99L, "select 1", emptyList(), null, ExecutionPurpose.QUERY, null, object : org.babyfish.jimmer.sql.runtime.SqlClientImplementor {})
        assertEquals(99L, Cursors.currentCursorId())
        assertFailsWith<IllegalStateException> {
            executor.openCursor(99L, "select 1", emptyList(), null, ExecutionPurpose.QUERY, null, object : org.babyfish.jimmer.sql.runtime.SqlClientImplementor {})
        }
        executor.closeCursor(99L)
        assertNull(Cursors.currentCursorId())
    }

    @Test
    fun testConnectionManagerStreamingWithProvider() {
        val connection = RecordingConnection()
        val manager = ConnectionManager.simpleConnectionManager { connection }
        val scope = manager.open(null)
        try {
            assertSame(connection, scope.connection())
        } finally {
            scope.close()
        }
        assertTrue(connection.closed)
        val connection2 = RecordingConnection()
        val defaulted = ConnectionManager.defaultConnectionManager { connection2 }
        val scope2 = defaulted.open(null)
        try {
            assertSame(connection2, scope2.connection())
        } finally {
            scope2.close()
        }
        assertNotNull(defaulted)
    }

    @Test
    fun testCustomExecutorIsUsedByClientRuntime() {
        val dbExecutor = SmileExecutor()
        val recording = object : Executor {
            var calls = 0
            private val delegate = DefaultExecutor()
            override fun <R> execute(args: Executor.Args<R>): R {
                calls++
                return delegate.execute(args)
            }
            override fun executeBatch(
                con: org.babyfish.jimmer.sql.runtime.SqlConnection,
                sql: String,
                generatedIdProp: org.babyfish.jimmer.meta.ImmutableProp?,
                purpose: ExecutionPurpose,
                sqlClient: org.babyfish.jimmer.sql.runtime.SqlClientImplementor,
                constraintViolationTranslatable: Boolean
            ): Executor.BatchContext = object : Executor.BatchContext {}
        }
        val client = newKSqlClient {
            setConnectionProvider { RecordingConnection() }
            setExecutor(dbExecutor)
        }.executor(recording)
        dbExecutor.rows = listOf(listOf(1L))
        dbExecutor.width = 1
        val result = client.createQuery(CommonSqlBook::class) {
            select(table.bookId)
        }.execute()
        assertEquals(listOf(1L), result)
        assertTrue(recording.calls > 0)
    }

}
