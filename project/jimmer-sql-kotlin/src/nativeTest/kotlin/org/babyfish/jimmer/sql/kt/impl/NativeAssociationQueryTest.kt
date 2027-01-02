package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.db.*
import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import kotlin.test.*

private class AssocExecutor : DbExecutor {
    val commands = mutableListOf<SqlCommand>()
    var rows: List<List<Any?>> = emptyList()
    var width: Int = 2
    var provider: ((SqlCommand) -> List<List<Any?>>)? = null
    override fun <T> executeQuery(connection: DbConnection, command: SqlCommand, mapper: (DbResultSet) -> T): T? {
        commands += command
        val rs = AssocResultSet(rows, width)
        return if (rs.next()) mapper(rs) else null
    }
    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int { commands += command; return 1 }
    override fun forEachQuery(connection: DbConnection, command: SqlCommand, consumer: (DbResultSet) -> Unit): Int {
        commands += command
        val currentRows = provider?.invoke(command) ?: rows
        val currentWidth = currentRows.firstOrNull()?.size ?: width
        var count = 0
        for (row in currentRows) {
            val rs = AssocResultSet(listOf(row), currentWidth)
            rs.next()
            consumer(rs)
            count++
        }
        return count
    }
}

private class AssocResultSet(private val rows: List<List<Any?>>, private val width: Int) : DbResultSet {
    private var index = -1
    override fun next(): Boolean = ++index < rows.size
    override fun get(index: Int): Any? = rows[this.index][index - 1]
    override fun get(name: String): Any? = error("not supported")
    override fun wasNull(): Boolean = false
    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = width
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = DbType.OTHER
    }
    override fun close() {}
}

private class AssocConnection : DbConnection {
    override fun createStatement(): DbStatement = error("unused")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = error("unused")
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) {}
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = false
    override fun close() {}
}

class NativeAssociationQueryTest {
    @Test
    fun testAssociationQueryAndExistsSubQuery() {
        val executor = AssocExecutor()
        val client = newKSqlClient {
            setConnectionProvider { AssocConnection() }
            setExecutor(executor)
        }
        executor.rows = listOf(listOf(1L, 10L))
        executor.width = 2
        val result = client.queries.forList(NativeAssocBook::authors) {
            where(table.target.name eq "A")
            select(table)
        }.execute()
        assertEquals(1, result.size)
        assertEquals(1L, (result[0].source() as NativeAssocBook).id)
        assertEquals(10L, (result[0].target() as NativeAssocAuthor).id)
        val sql = executor.commands.last().sql
        assertTrue(sql.contains("from NATIVE_ASSOC_BOOK_AUTHOR tb_1_"), sql)
        assertTrue(sql.contains("left join") || sql.contains("inner join"), sql)
        assertTrue(sql.contains("tb_1_.AUTHOR_ID = tb_2_.ID"), sql)

        executor.rows = listOf(listOf(1L, "B", 10L, "A"))
        executor.width = 4
        val tuple = client.queries.forList(NativeAssocBook::authors) {
            select(table.source, table.target)
        }.execute()
        assertEquals(1, tuple.size)
        assertEquals("B", tuple[0]._1.name)
        assertEquals("A", tuple[0]._2.name)

        executor.rows = listOf(listOf(1L))
        executor.width = 1
        val filtered = client.createQuery(NativeAssocBook::class) {
            where(exists(subQueries.forList(NativeAssocBook::authors) {
                where(table.target.name eq "A")
                select(constant(1))
            }))
            select(table.id)
        }.execute()
        assertEquals(listOf(1L), filtered)
        assertTrue(executor.commands.last().sql.contains("exists(select"), executor.commands.last().sql)
        assertTrue(executor.commands.last().sql.contains("from NATIVE_ASSOC_BOOK_AUTHOR"), executor.commands.last().sql)

        val implicitExists = client.createQuery(NativeAssocBook::class) {
            where(table.authors { name eq "A" })
            select(table.id)
        }.execute()
        assertEquals(listOf(1L), implicitExists)
        val implicitSql = executor.commands.last().sql
        assertTrue(implicitSql.contains("exists (select ? from NATIVE_ASSOC_BOOK_AUTHOR"), implicitSql)
        assertTrue(implicitSql.contains("NATIVE_ASSOC_AUTHOR"), implicitSql)
    }

    @Test
    fun testAssociationFetcherListAndLoader() {
        val executor = AssocExecutor()
        val client = newKSqlClient {
            setConnectionProvider { AssocConnection() }
            setExecutor(executor)
        }
        executor.provider = { command ->
            if (command.sql.contains("from NATIVE_ASSOC_BOOK tb_1_") && !command.sql.contains("NATIVE_ASSOC_AUTHOR")) {
                listOf(listOf(1L, "B"))
            } else if (command.sql.contains("NATIVE_ASSOC_AUTHOR")) {
                listOf(listOf(10L, "A", 1L))
            } else emptyList()
        }
        val books = client.createQuery(NativeAssocBook::class) {
            select(table.fetchBy {
                name()
                authors { name() }
            })
        }.execute()
        assertEquals(1, books.size)
        assertEquals(listOf("A"), books[0].authors.map { it.name })
        val parent = NativeAssocBook {
            id = 1L
            name = "B"
        }
        val loaded = client.loaders.list(NativeAssocBook::authors).batchLoad(listOf(parent))
        assertEquals(listOf(10L), loaded[parent]?.map { it.id })
        assertTrue(executor.commands.any { it.sql.contains("NATIVE_ASSOC_BOOK_AUTHOR") })
    }


    @Test
    fun testAssociationInsertFromBaseQuery() {
        val executor = AssocExecutor()
        val client = newKSqlClient {
            setConnectionProvider { AssocConnection() }
            setExecutor(executor)
        }
        val source = client.createBaseQuery(NativeAssocBook::class) {
            select(table)
        }.asBaseTable()
        val count = client.createInsertForList(NativeAssocBook::authors, source) {
            set(table.sourceId, sourceTable.id)
            set(table.targetId, sourceTable.id)
        }.execute()
        assertEquals(1, count)
        val sql = executor.commands.last().sql
        assertTrue(sql.contains("insert into NATIVE_ASSOC_BOOK_AUTHOR"), sql)
        assertTrue(sql.contains("BOOK_ID"), sql)
        assertTrue(sql.contains("AUTHOR_ID"), sql)
        assertTrue(sql.contains("select"), sql)
    }

}
