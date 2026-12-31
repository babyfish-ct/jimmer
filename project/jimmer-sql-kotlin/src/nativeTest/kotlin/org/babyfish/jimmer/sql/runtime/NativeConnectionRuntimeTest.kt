package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbStatement

private class RuntimeConnection : DbConnection {
    var closed = false
    var preparedSql: String? = null
    override fun createStatement(): DbStatement = error("unused")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement {
        preparedSql = sql
        return object : DbPreparedStatement {
            override fun bind(index: Int, value: Any?, type: org.babyfish.jimmer.sql.db.DbType?) {}
            override fun addBatch() {}
            override fun clearParameters() {}
            override fun executeQuery(): org.babyfish.jimmer.sql.db.DbResultSet = error("unused")
            override fun executeUpdate(): Int = 0
            override fun executeBatch(): List<Int> = emptyList()
            override fun getGeneratedKeys(): org.babyfish.jimmer.sql.db.DbResultSet = error("unused")
            override fun execute(sql: String): Boolean = false
            override fun executeUpdate(sql: String): Int = 0
            override fun close() {}
        }
    }
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) {}
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = closed
    override fun close() { closed = true }
}

class NativeConnectionRuntimeTest {

    @Test
    fun testConnectionManagerScopesAndExecutor() {
        val connection = RuntimeConnection()
        val manager = ConnectionManager.singleConnectionManager(connection)
        assertEquals(7, manager.execute { 7 })
        assertEquals(8, manager.execute(connection) { 8 })
        val scope = manager.open(connection)
        assertSame(connection, scope.connection())
        scope.close()
        assertEquals(false, connection.closed)

        var opened = 0
        val closingConnection = RuntimeConnection()
        val simple = ConnectionManager.simpleConnectionManager(DbConnectionProvider {
            opened++
            if (opened == 1) closingConnection else RuntimeConnection()
        })
        assertEquals("x", simple.execute { "x" })
        assertEquals(1, opened)
        assertTrue(closingConnection.closed)

        assertFailsWith<IllegalArgumentException> {
            ConnectionManager.EXTERNAL_ONLY.execute<Int> { 1 }
        }
        assertEquals(3, ConnectionManager.EXTERNAL_ONLY.execute(connection) { 3 })

        val factory = StatementFactory { con, sql -> con.prepareStatement(sql) }
        val prepared = factory.preparedStatement(connection, "select 1")
        assertEquals("select 1", connection.preparedSql)
        prepared.close()
    }
}
