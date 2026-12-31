package org.babyfish.jimmer.sql.db

import org.babyfish.jimmer.sql.ast.expr.eq
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class MemoryResultSet(
    private val rows: List<Map<String, Any?>>,
    private val metadata: DbResultSetMetaData
) : DbResultSet {
    private var index = -1
    private var lastNull = false
    var closed = false
    override fun next(): Boolean {
        index++
        return index < rows.size
    }
    override fun get(index: Int): Any? {
        val value = rows[this.index].values.toList()[index - 1]
        lastNull = value == null
        return value
    }
    override fun get(name: String): Any? {
        val value = rows[index][name]
        lastNull = value == null
        return value
    }
    override fun wasNull(): Boolean = lastNull
    override fun getMetaData(): DbResultSetMetaData = metadata
    override fun close() { closed = true }
}

private class MemoryMetaData(private val labels: List<String>, private val types: List<DbType>) : DbResultSetMetaData {
    override fun getColumnCount(): Int = labels.size
    override fun getColumnLabel(index: Int): String = labels[index - 1]
    override fun getColumnType(index: Int): DbType = types[index - 1]
}

private class MemoryStatement(private val owner: MemoryConnection) : DbStatement {
    var closed = false
    override fun execute(sql: String): Boolean = true
    override fun executeUpdate(sql: String): Int {
        owner.updates += sql
        return 1
    }
    override fun close() { closed = true }
}

private class MemoryPreparedStatement(private val owner: MemoryConnection, private val sql: String) : DbPreparedStatement {
    private val parameters = mutableMapOf<Int, Pair<Any?, DbType?>>()
    var closed = false
    override fun bind(index: Int, value: Any?, type: DbType?) { parameters[index] = value to type }
    override fun addBatch() { owner.batchCount++ }
    override fun clearParameters() { parameters.clear() }
    override fun executeQuery(): DbResultSet = MemoryResultSet(owner.rows, owner.metaData)
    override fun executeUpdate(): Int {
        owner.updates += "$sql|$parameters"
        return 3
    }
    override fun executeBatch(): List<Int> = listOf(1, 2)
    override fun getGeneratedKeys(): DbResultSet = MemoryResultSet(emptyList(), MemoryMetaData(emptyList(), emptyList()))
    override fun execute(sql: String): Boolean = true
    override fun executeUpdate(sql: String): Int = 1
    override fun close() { closed = true }
}

private class MemoryConnection : DbConnection {
    val updates = mutableListOf<String>()
    var batchCount = 0
    var rows: List<Map<String, Any?>> = listOf(mapOf("id" to 7L, "name" to null))
    val metaData = MemoryMetaData(listOf("id", "name"), listOf(DbType.LONG, DbType.STRING))
    var committed = false
    var rolledBack = false
    var autoCommit = true
    var closed = false
    override fun createStatement(): DbStatement = MemoryStatement(this)
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = MemoryPreparedStatement(this, sql)
    override fun commit() { committed = true }
    override fun rollback() { rolledBack = true }
    override fun setAutoCommit(autoCommit: Boolean) { this.autoCommit = autoCommit }
    override fun getAutoCommit(): Boolean = autoCommit
    override fun isClosed(): Boolean = closed
    override fun close() { closed = true }
}

class NativeDbSpiContractTest {

    @Test
    fun testDefaultExecutor() {
        val connection = MemoryConnection()
        val executor = DefaultDbExecutor()
        var prepared: MemoryPreparedStatement? = null
        val command = SqlCommand(
            "select id, name from t where id = ?",
            listOf(SqlParameter(1, 7L, DbType.LONG))
        )
        val result = executor.executeQuery(connection, command) { rs ->
            val meta = rs.getMetaData()
            assertEquals(2, meta.getColumnCount())
            assertEquals("id", meta.getColumnLabel(1))
            assertEquals(DbType.LONG, meta.getColumnType(1))
            val id = rs.get("id")
            val name = rs.get("name")
            assertTrue(rs.wasNull())
            id to name
        }
        assertEquals(7L to null, result)
        assertEquals(3, executor.executeUpdate(connection, command))
        assertEquals(listOf(1, 2), executor.executeBatch(connection, SqlCommand("insert into t values (?)", command.parameters)))
        assertEquals(1, connection.batchCount)
        assertTrue(connection.updates.isNotEmpty())
    }
}

class NativeDbConnectionContextTest {

    @Test
    fun testConnectionContextStack() {
        val outer = MemoryConnection()
        val inner = MemoryConnection()
        assertNull(DbConnectionContext.peek())
        assertNull(DbConnectionContext.currentConnection())
        val outerCtx = DbConnectionContext.push(outer)
        assertSame(outerCtx, DbConnectionContext.peek())
        assertSame(outer, DbConnectionContext.currentConnection())
        val innerCtx = DbConnectionContext.push(inner)
        assertSame(innerCtx, DbConnectionContext.peek())
        assertSame(inner, DbConnectionContext.currentConnection())
        assertFailsWith<IllegalStateException> { DbConnectionContext.pop(outerCtx) }
        DbConnectionContext.pop(innerCtx)
        assertSame(outer, DbConnectionContext.currentConnection())
        DbConnectionContext.pop(outerCtx)
        assertNull(DbConnectionContext.peek())
    }
}

class NativeTransactionManagerTest {

    @Test
    fun testCommitRollbackAndConnectionLifecycle() {
        val connection = MemoryConnection()
        val manager = SimpleDbTransactionManager(DbConnectionProvider { connection })
        assertEquals(42, manager.execute { 42 })
        assertTrue(connection.autoCommit)
        assertTrue(connection.committed)
        assertTrue(connection.closed)

        val failing = MemoryConnection()
        val failingManager = SimpleDbTransactionManager(DbConnectionProvider { failing })
        assertFailsWith<IllegalStateException> {
            failingManager.execute { error("boom") }
        }
        assertTrue(failing.rolledBack)
        assertTrue(failing.closed)
    }
}

class NativeForEachQueryTest {
    @Test
    fun testForEachQueryAndClientList() {
        val connection = MemoryConnection()
        connection.rows = listOf(
            mapOf("id" to 1L, "name" to "a"),
            mapOf("id" to 2L, "name" to "b")
        )
        val executor = DefaultDbExecutor()
        val values = mutableListOf<String>()
        val count = executor.forEachQuery(connection, SqlCommand("select id, name from t")) { rs ->
            values += rs.get("name").toString()
        }
        assertEquals(2, count)
        assertEquals(listOf("a", "b"), values)

        val client = org.babyfish.jimmer.sql.client.CommonSqlClient(
            org.babyfish.jimmer.sql.client.SqlClientBuilder()
                .executor(executor)
                .connectionProvider { connection }
                .build()
        )
        val ids = client.executeQueryList(SqlCommand("select id from t")) { it.get("id") as Long }
        assertEquals(listOf(1L, 2L), ids)
    }
}

class NativeQueryExecutionHookTest {
    @Test
    fun testSelectQueryThroughDbExecutor() {
        val connection = MemoryConnection()
        connection.rows = listOf(
            mapOf("id" to 1L, "name" to "a"),
            mapOf("id" to 2L, "name" to "b")
        )
        val client = org.babyfish.jimmer.sql.client.CommonSqlClient(
            org.babyfish.jimmer.sql.client.SqlClientBuilder()
                .executor(DefaultDbExecutor())
                .connectionProvider { connection }
                .build()
        )
        val query = org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder(
            listOf(
                org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Long>("id", DbType.LONG),
                org.babyfish.jimmer.sql.ast.expr.ColumnExpression<String>("name", DbType.STRING)
            )
        ).from("t")
        val rows = client.select(query)
        assertEquals(listOf(listOf<Any?>(1L, "a"), listOf<Any?>(2L, "b")), rows)
    }
}

class NativeMutationExecutionHookTest {
    @Test
    fun testMutationCommandsThroughDbExecutor() {
        val connection = MemoryConnection()
        val client = org.babyfish.jimmer.sql.client.CommonSqlClient(
            org.babyfish.jimmer.sql.client.SqlClientBuilder()
                .executor(DefaultDbExecutor())
                .connectionProvider { connection }
                .build()
        )
        val insert = org.babyfish.jimmer.sql.ast.expr.InsertBuilder(
            "book",
            listOf("id", "name"),
            listOf(
                org.babyfish.jimmer.sql.ast.expr.Expressions.constant(1L, DbType.LONG),
                org.babyfish.jimmer.sql.ast.expr.Expressions.constant("a", DbType.STRING)
            )
        )
        val update = org.babyfish.jimmer.sql.ast.expr.UpdateBuilder("book")
            .set("name", org.babyfish.jimmer.sql.ast.expr.Expressions.constant("b", DbType.STRING))
            .where(
                org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Long>("id", DbType.LONG)
                    .eq(org.babyfish.jimmer.sql.ast.expr.Expressions.constant(1L, DbType.LONG))
            )
        val delete = org.babyfish.jimmer.sql.ast.expr.DeleteBuilder("book")
            .where(
                org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Long>("id", DbType.LONG)
                    .eq(org.babyfish.jimmer.sql.ast.expr.Expressions.constant(1L, DbType.LONG))
            )
        val upsert = org.babyfish.jimmer.sql.ast.expr.UpsertBuilder(
            "book",
            listOf("id"),
            listOf("id", "name"),
            listOf(
                org.babyfish.jimmer.sql.ast.expr.Expressions.constant(1L, DbType.LONG),
                org.babyfish.jimmer.sql.ast.expr.Expressions.constant("a", DbType.STRING)
            ),
            listOf("name" to org.babyfish.jimmer.sql.ast.expr.Expressions.constant("b", DbType.STRING))
        )
        assertEquals(3, client.executeInsert(insert))
        assertEquals(3, client.executeUpdate(update))
        assertEquals(3, client.executeDelete(delete))
        assertEquals(3, client.executeUpsert(upsert))
        assertEquals(4, connection.updates.size)
    }
}
