package org.babyfish.jimmer.sql.db

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class TestResultSet(
    private val rows: List<List<Any?>>,
    private val labels: List<String> = listOf("ID"),
    private val failOnClose: Boolean = false
) : DbResultSet {

    private var index = -1
    private var closed = false
    private var wasNullValue = false

    override fun next(): Boolean {
        if (closed) throw DbException("closed")
        index++
        return index < rows.size
    }

    override fun get(index: Int): Any? {
        val value = rows[this.index].getOrNull(index - 1)
        wasNullValue = value == null
        return value
    }

    override fun get(name: String): Any? {
        val pos = labels.indexOf(name)
        if (pos < 0) throw DbValueException("missing column $name")
        return get(pos + 1)
    }

    override fun wasNull(): Boolean = wasNullValue

    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = labels.size
        override fun getColumnLabel(index: Int): String = labels.getOrElse(index - 1) { "column_$index" }
        override fun getColumnType(index: Int): DbType = DbType.STRING
    }

    override fun close() {
        closed = true
        if (failOnClose) throw DbException("close failed")
    }
}

private open class TestPreparedStatement(
    private val sql: String,
    var rows: List<List<Any?>> = emptyList(),
    var labels: List<String> = listOf("ID"),
    var updateCount: Int = 0,
    var generatedRows: List<List<Any?>> = emptyList()
) : DbPreparedStatement {

    val bindings = linkedMapOf<Int, Pair<Any?, DbType?>>()
    val batchRows = mutableListOf<List<Pair<Any?, DbType?>>>()
    var queryExecuted = false
    var updateExecuted = false
    var batchExecuted = false
    var addBatchCount = 0
    var closed = false
    var fetchSizeSet: Int? = null
    var failOnClose = false
    var failOnQuery = false

    override fun bind(index: Int, value: Any?, type: DbType?) {
        bindings[index] = value to type
    }

    override fun addBatch() {
        addBatchCount++
        batchRows.add(bindings.values.toList())
    }

    override fun clearParameters() {
        bindings.clear()
    }

    override fun setFetchSize(fetchSize: Int) {
        fetchSizeSet = fetchSize
    }

    override fun execute(sql: String): Boolean = false

    override fun executeUpdate(sql: String): Int = updateCount

    override fun executeQuery(): DbResultSet {
        queryExecuted = true
        if (failOnQuery) throw DbException("query failed")
        return TestResultSet(rows, labels, failOnClose)
    }

    override fun executeUpdate(): Int {
        updateExecuted = true
        return updateCount
    }

    override fun executeBatch(): List<Int> {
        batchExecuted = true
        return List(if (batchRows.isEmpty()) 1 else batchRows.size) { updateCount }
    }

    override fun getGeneratedKeys(): DbResultSet = TestResultSet(generatedRows)

    override fun close() {
        closed = true
        if (failOnClose) throw DbException("close failed")
    }
}

private open class TestConnection : DbConnection {

    val prepared = mutableListOf<TestPreparedStatement>()
    var statement: DbStatement? = null
    var autoCommitState = true
    var closed = false
    var commits = 0
    var rollbacks = 0
    var autoCommitHistory = mutableListOf<Boolean>()
    var failOnClose = false
    var failOnCommit = false
    var failOnRollback = false
    var preparedResult: (String, Boolean) -> TestPreparedStatement = { sql, _ -> TestPreparedStatement(sql) }

    override fun createStatement(): DbStatement =
        object : DbStatement {
            override fun execute(sql: String): Boolean = false
            override fun executeUpdate(sql: String): Int = 0
            override fun close() {}
        }.also { statement = it }

    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement =
        preparedResult(sql, generatedKeys).also { prepared += it }

    override fun commit() {
        commits++
        if (failOnCommit) throw DbException("commit failed")
    }

    override fun rollback() {
        rollbacks++
        if (failOnRollback) throw DbException("rollback failed")
    }

    override fun setAutoCommit(autoCommit: Boolean) {
        autoCommitHistory += autoCommit
        this.autoCommitState = autoCommit
    }

    override fun getAutoCommit(): Boolean = autoCommitState

    override fun isClosed(): Boolean = closed

    override fun close() {
        closed = true
        if (failOnClose) throw DbException("close failed")
    }
}

private fun command(
    sql: String,
    vararg params: SqlParameter,
    batches: List<List<SqlParameter>> = emptyList()
): SqlCommand = SqlCommand(sql, params.toList(), batches)

class CommonDbSpiTest {

    @Test
    fun testDbTypeEntries() {
        assertEquals(20, DbType.entries.size)
        assertEquals(DbType.BOOLEAN, DbType.entries.first())
        assertEquals(DbType.OTHER, DbType.entries.last())
        assertEquals(DbType.UUID, DbType.valueOf("UUID"))
    }

    @Test
    fun testExceptionHierarchyAndMessages() {
        val cause = IllegalStateException("root")
        val timeout = DbTimeoutException("timeout", cause)
        val value = DbValueException("value", cause)
        val base = DbException("base", cause)
        assertTrue(timeout is DbException)
        assertTrue(value is DbException)
        assertEquals("timeout", timeout.message)
        assertEquals("value", value.message)
        assertEquals("base", base.message)
        assertSame(cause, timeout.cause)
        assertSame(cause, value.cause)
        assertSame(cause, base.cause)
    }

    @Test
    fun testSqlParameterAndCommandDataClasses() {
        val p1 = SqlParameter(1, 10L, DbType.LONG)
        val p2 = SqlParameter(1, 10L, DbType.LONG)
        val p3 = SqlParameter(2, "x", null)
        assertEquals(p1, p2)
        assertEquals(p1.hashCode(), p2.hashCode())
        assertNotEquals(p1, p3)
        val c = command("select 1", p1, p3)
        assertEquals("select 1", c.sql)
        assertEquals(listOf(p1, p3), c.parameters)
        assertTrue(c.batchParameters.isEmpty())
        assertEquals(c, c.copy())
        assertEquals(emptyList(), SqlCommand("delete").parameters)
    }

    @Test
    fun testDbConnectionDefaultSavepointMethods() {
        val connection = TestConnection()
        assertFailsWith<UnsupportedOperationException> { connection.setSavepoint() }
        assertFailsWith<UnsupportedOperationException> {
            connection.rollback(object : DbSavepoint {})
        }
        assertFailsWith<UnsupportedOperationException> {
            connection.releaseSavepoint(object : DbSavepoint {})
        }
    }

    @Test
    fun testDbConnectionProviderIsFunctionalInterface() {
        val connection = TestConnection()
        val provider = DbConnectionProvider { connection }
        val first = provider.openConnection()
        val second = provider.openConnection()
        assertSame(connection, first)
        assertSame(connection, second)
    }

    @Test
    fun testDefaultExecutorExecuteQueryBindsAndMapsFirstRow() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = listOf(listOf(1L), listOf(2L)))
        connection.preparedResult = { _, _ -> statement }
        val executor = DefaultDbExecutor()
        val result = executor.executeQuery(
            connection,
            command("select id from t where id > ?", SqlParameter(1, 0L, DbType.LONG))
        ) { it.get(1) }
        assertEquals(1L, result)
        assertEquals(0L to DbType.LONG, statement.bindings[1])
        assertTrue(statement.queryExecuted)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteQueryReturnsNullWhenEmpty() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = emptyList())
        connection.preparedResult = { _, _ -> statement }
        val result = DefaultDbExecutor().executeQuery(connection, command("q")) { "value" }
        assertNull(result)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteQueryClosesOnMapperFailure() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = listOf(listOf(1L)))
        connection.preparedResult = { _, _ -> statement }
        assertFailsWith<IllegalStateException> {
            DefaultDbExecutor().executeQuery(connection, command("q")) {
                throw IllegalStateException("boom")
            }
        }
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorForEachQueryVisitsAllRows() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = listOf(listOf(1), listOf(2), listOf(3)))
        connection.preparedResult = { _, _ -> statement }
        val values = mutableListOf<Any?>()
        val count = DefaultDbExecutor().forEachQuery(connection, command("q")) {
            values += it.get(1)
        }
        assertEquals(3, count)
        assertEquals(listOf<Any?>(1, 2, 3), values)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorForEachQueryClosesOnConsumerFailure() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = listOf(listOf(1)))
        connection.preparedResult = { _, _ -> statement }
        assertFailsWith<IllegalArgumentException> {
            DefaultDbExecutor().forEachQuery(connection, command("q")) {
                throw IllegalArgumentException("consumer")
            }
        }
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteUpdate() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("u", updateCount = 7)
        connection.preparedResult = { _, _ -> statement }
        val count = DefaultDbExecutor().executeUpdate(
            connection,
            command("update t set a = ? where id = ?", SqlParameter(1, "v"), SqlParameter(2, 1L))
        )
        assertEquals(7, count)
        assertTrue(statement.updateExecuted)
        assertEquals("v" to null, statement.bindings[1])
        assertEquals(1L to null, statement.bindings[2])
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteUpdateRejectsNonPositiveIndex() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("u")
        connection.preparedResult = { _, _ -> statement }
        assertFailsWith<DbException> {
            DefaultDbExecutor().executeUpdate(connection, command("u", SqlParameter(0, 1)))
        }
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteBatchWithoutBatchParameters() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("b", updateCount = 1)
        connection.preparedResult = { _, _ -> statement }
        val result = DefaultDbExecutor().executeBatch(
            connection,
            command("insert into t values (?)", SqlParameter(1, "x"))
        )
        assertEquals(listOf(1), result)
        assertEquals(1, statement.addBatchCount)
        assertEquals(1, statement.batchRows.size)
        assertEquals("x", statement.batchRows[0][0].first)
        assertNull(statement.batchRows[0][0].second)
        assertTrue(statement.batchExecuted)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteBatchWithBatchParameters() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("b", updateCount = 1)
        connection.preparedResult = { _, _ -> statement }
        val result = DefaultDbExecutor().executeBatch(
            connection,
            command(
                "insert into t values (?, ?)",
                batches = listOf(
                    listOf(SqlParameter(1, "a"), SqlParameter(2, 1)),
                    listOf(SqlParameter(1, "b"), SqlParameter(2, 2))
                )
            )
        )
        assertEquals(listOf(1, 1), result)
        assertEquals(2, statement.addBatchCount)
        assertEquals("a" to null, statement.batchRows[0][0].first to null)
        assertEquals("b" to null, statement.batchRows[1][0].first to null)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteBatchRejectsInvalidRowIndex() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("b")
        connection.preparedResult = { _, _ -> statement }
        assertFailsWith<DbException> {
            DefaultDbExecutor().executeBatch(
                connection,
                command(
                    "b",
                    batches = listOf(listOf(SqlParameter(0, 1)))
                )
            )
        }
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorSwallowsCloseFailureOnPreparedStatement() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("q", rows = listOf(listOf(1)))
        statement.failOnClose = true
        connection.preparedResult = { _, _ -> statement }
        val value = DefaultDbExecutor().executeQuery(connection, command("q")) { it.get(1) }
        assertEquals(1, value)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorSwallowsCloseFailureOnResultSet() {
        val connection = TestConnection()
        val statement = object : TestPreparedStatement("q") {
            override fun executeQuery(): DbResultSet =
                TestResultSet(listOf(listOf(1)), failOnClose = true)
        }
        connection.preparedResult = { _, _ -> statement }
        val count = DefaultDbExecutor().forEachQuery(connection, command("q")) { it.get(1) }
        assertEquals(1, count)
        assertTrue(statement.closed)
    }

    @Test
    fun testDefaultExecutorExecuteBatchDefaultImplementationOnExecutorInterface() {
        val connection = TestConnection()
        val statement = TestPreparedStatement("u", updateCount = 4)
        connection.preparedResult = { _, _ -> statement }
        val executor = object : DbExecutor {
            private val delegate = DefaultDbExecutor()
            override fun <T> executeQuery(
                connection: DbConnection,
                command: SqlCommand,
                mapper: (DbResultSet) -> T
            ): T? = delegate.executeQuery(connection, command, mapper)

            override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int =
                delegate.executeUpdate(connection, command)

            override fun forEachQuery(
                connection: DbConnection,
                command: SqlCommand,
                consumer: (DbResultSet) -> Unit
            ): Int = delegate.forEachQuery(connection, command, consumer)
        }
        assertEquals(listOf(4), executor.executeBatch(connection, command("u")))
    }

    @Test
    fun testSimpleTransactionManagerCommitsAndRestoresAutoCommit() {
        val connection = TestConnection()
        val manager = SimpleDbTransactionManager { connection }
        val result = manager.execute { "ok" }
        assertEquals("ok", result)
        assertEquals(listOf(false, true), connection.autoCommitHistory)
        assertEquals(1, connection.commits)
        assertEquals(0, connection.rollbacks)
        assertTrue(connection.closed)
    }

    @Test
    fun testSimpleTransactionManagerKeepsExistingAutoCommitFalse() {
        val connection = TestConnection().also { it.autoCommitState = false }
        val result = SimpleDbTransactionManager { connection }.execute { 42 }
        assertEquals(42, result)
        assertTrue(connection.autoCommitHistory.isEmpty())
        assertEquals(1, connection.commits)
        assertTrue(connection.closed)
    }

    @Test
    fun testSimpleTransactionManagerRollsBackOnFailureAndRethrows() {
        val connection = TestConnection()
        val failure = IllegalStateException("failure")
        val thrown = assertFailsWith<IllegalStateException> {
            SimpleDbTransactionManager { connection }.execute { throw failure }
        }
        assertSame(failure, thrown)
        assertEquals(0, connection.commits)
        assertEquals(1, connection.rollbacks)
        assertTrue(connection.closed)
    }

    @Test
    fun testSimpleTransactionManagerPreservesPrimaryFailureWhenRollbackFails() {
        val connection = TestConnection().also { it.failOnRollback = true }
        val thrown = assertFailsWith<IllegalArgumentException> {
            SimpleDbTransactionManager { connection }.execute {
                throw IllegalArgumentException("primary")
            }
        }
        assertEquals("primary", thrown.message)
        assertTrue(connection.closed)
    }

    @Test
    fun testSimpleTransactionManagerClosesEvenWhenAutoCommitRestoreFails() {
        val connection = object : TestConnection() {
            override fun setAutoCommit(autoCommit: Boolean) {
                super.setAutoCommit(autoCommit)
                if (autoCommit) throw DbException("restore failed")
            }
        }
        val result = SimpleDbTransactionManager { connection }.execute { "done" }
        assertEquals("done", result)
        assertTrue(connection.closed)
    }

    @Test
    fun testSimpleTransactionManagerExecuteReadOnlyDefaultsToExecute() {
        val connection = TestConnection()
        val manager = SimpleDbTransactionManager { connection }
        assertEquals(3, manager.executeReadOnly { 3 })
        assertEquals(1, connection.commits)
    }

    @Test
    fun testDbConnectionContextPushPopAndNested() {
        val c1 = TestConnection()
        val c2 = TestConnection()
        assertNull(DbConnectionContext.peek())
        assertNull(DbConnectionContext.currentConnection())
        val outer = DbConnectionContext.push(c1)
        assertSame(outer, DbConnectionContext.peek())
        assertSame(c1, DbConnectionContext.currentConnection())
        val inner = DbConnectionContext.push(c2)
        assertSame(inner, DbConnectionContext.peek())
        assertSame(c2, DbConnectionContext.currentConnection())
        DbConnectionContext.pop(inner)
        assertSame(c1, DbConnectionContext.currentConnection())
        DbConnectionContext.pop(outer)
        assertNull(DbConnectionContext.peek())
    }

    @Test
    fun testDbConnectionContextRejectsMismatchedPop() {
        val outer = DbConnectionContext.push(TestConnection())
        val inner = DbConnectionContext.push(TestConnection())
        assertFailsWith<IllegalStateException> {
            DbConnectionContext.pop(outer)
        }
        DbConnectionContext.pop(inner)
        DbConnectionContext.pop(outer)
    }

    @Test
    fun testDbStatementAndResultSetDefaults() {
        val statement = object : DbStatement {
            var closed = false
            override fun execute(sql: String): Boolean = true
            override fun executeUpdate(sql: String): Int = 2
            override fun setFetchSize(fetchSize: Int) {}
            override fun close() { closed = true }
        }
        assertTrue(statement.execute("x"))
        assertEquals(2, statement.executeUpdate("x"))
        statement.close()
        assertTrue(statement.closed)

        val rs = TestResultSet(listOf(listOf(1L, null)), listOf("A", "B"))
        assertTrue(rs.next())
        assertEquals(1L, rs.get("A"))
        assertFalse(rs.wasNull())
        assertNull(rs.get(2))
        assertTrue(rs.wasNull())
        assertEquals(2, rs.getMetaData().getColumnCount())
        assertEquals("B", rs.getMetaData().getColumnLabel(2))
        assertFalse(rs.next())
        rs.close()
    }

    @Test
    fun testDbResultSetMissingColumnThrows() {
        val rs = TestResultSet(listOf(listOf(1L)), listOf("A"))
        rs.next()
        assertFailsWith<DbValueException> { rs.get("B") }
    }

    @Test
    fun testDbConnectionClosedState() {
        val connection = TestConnection()
        assertFalse(connection.isClosed())
        connection.close()
        assertTrue(connection.isClosed())
    }

    @Test
    fun testDbValueReaderAndWriterInterfaces() {
        val reader = object : DbValueReader {
            override fun read(resultSet: DbResultSet, index: Int, type: DbType?): Any? =
                resultSet.get(index)
            override fun read(resultSet: DbResultSet, name: String, type: DbType?): Any? =
                resultSet.get(name)
        }
        val rs = TestResultSet(listOf(listOf("x")), listOf("V"))
        rs.next()
        assertEquals("x", reader.read(rs, 1, DbType.STRING))
        assertEquals("x", reader.read(rs, "V", DbType.STRING))
        val statement = TestPreparedStatement("u")
        val writer = object : DbValueWriter {
            override fun write(statement: DbPreparedStatement, index: Int, value: Any?, type: DbType?) {
                statement.bind(index, value, type)
            }
        }
        writer.write(statement, 1, "v", DbType.STRING)
        assertEquals("v" to DbType.STRING, statement.bindings[1])
    }
}
