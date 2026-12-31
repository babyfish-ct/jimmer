package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.db.*
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.*
import kotlin.test.*

private class QueueExecutor : DbExecutor {
    val commands = mutableListOf<SqlCommand>()
    val handlers = mutableListOf<(SqlCommand) -> List<List<Any?>>>()

    override fun <T> executeQuery(connection: DbConnection, command: SqlCommand, mapper: (DbResultSet) -> T): T? {
        commands += command
        val rows = handlers.firstOrNull { it(command) != null }?.invoke(command) ?: emptyList()
        val columns = rows.maxOfOrNull { it.size } ?: 0
        val rs = ListResultSet(rows, columns)
        return if (rs.next()) mapper(rs) else null
    }

    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        commands += command
        return 1
    }

    override fun forEachQuery(connection: DbConnection, command: SqlCommand, consumer: (DbResultSet) -> Unit): Int {
        commands += command
        val rows = if (command.sql.contains("from NATIVE_LIST_PARENT")) {
            listOf(listOf(1L, "P1"))
        } else if (command.sql.contains("NATIVE_LIST_CHILD")) {
            listOf(listOf(10L, "C1"), listOf(11L, "C2"))
        } else {
            emptyList()
        }
        val rs = ListResultSet(rows, rows.firstOrNull()?.size ?: 0)
        var count = 0
        while (rs.next()) {
            consumer(rs)
            count++
        }
        return count
    }
}

private class ListResultSet(private val rows: List<List<Any?>>, private val count: Int) : DbResultSet {
    private var index = -1
    override fun next(): Boolean = ++index < rows.size
    override fun get(index: Int): Any? = rows[this.index][index - 1]
    override fun get(name: String): Any? = error("not supported")
    override fun wasNull(): Boolean = false
    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = count
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = DbType.OTHER
    }
    override fun close() {}
}

private class EmptyConnection : DbConnection {
    override fun createStatement(): DbStatement = error("not used")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = error("not used")
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) {}
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = false
    override fun close() {}
}

class NativeListFetcherTest {

    @Test
    fun testFetcherReferenceListAndLoader() {
        val executor = QueueExecutor()
        val client = newKSqlClient {
            setConnectionProvider { EmptyConnection() }
            setExecutor(executor)
        }
        val parents = client.createQuery(NativeListParent::class) {
            select(table.fetchBy {
                name()
                children { name() }
            })
        }.execute()
        assertEquals(1, parents.size)
        assertEquals("P1", parents[0].name)
        assertEquals(listOf("C1", "C2"), parents[0].children.map { it.name })

        val parent = NativeListParent {
            id = 1L
            name = "P1"
        }
        val loaded = client.loaders.list(NativeListParent::children)
            .batchLoad(listOf(parent))
        assertEquals(listOf(10L, 11L), loaded[parent]?.map { it.id })

        val filtered = client.createQuery(NativeListParent::class) {
            where(table.children { name eq "C1" })
            select(table.id)
        }.execute()
        assertEquals(listOf(1L), filtered)
        val existsSql = executor.commands.last().sql
        assertTrue(existsSql.contains("exists ("), existsSql)
        assertTrue(existsSql.contains("NATIVE_LIST_CHILD tb_2_"), existsSql)
        assertTrue(existsSql.contains("tb_1_.ID = tb_2_.PARENT_ID"), existsSql)
    }
}
