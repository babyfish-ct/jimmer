package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.db.*
import org.babyfish.jimmer.sql.kt.common.model.*
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.ast.query.example
import org.babyfish.jimmer.meta.ImmutableType
import kotlin.test.*

private class ResultSet(private val rows: List<List<Any?>>, private val count: Int) : DbResultSet {
    private var index = -1
    override fun next(): Boolean = ++index < rows.size
    override fun get(index: Int): Any? = rows[this.index][index - 1]
    override fun get(name: String): Any? = error("name read not supported")
    override fun wasNull(): Boolean = false
    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = count
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = DbType.OTHER
    }
    override fun close() {}
}

internal class SmileExecutor : DbExecutor {
    val commands = mutableListOf<SqlCommand>()
    var rows: List<List<Any?>> = emptyList()
    var width: Int = 2
    var updateCount: Int = 1
    override fun <T> executeQuery(connection: DbConnection, command: SqlCommand, mapper: (DbResultSet) -> T): T? {
        commands += command
        val rs = ResultSet(rows, width)
        return if (rs.next()) mapper(rs) else null
    }
    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        commands += command
        return updateCount
    }
    override fun forEachQuery(connection: DbConnection, command: SqlCommand, consumer: (DbResultSet) -> Unit): Int {
        commands += command
        var n = 0
        for (row in rows) {
            val rs = ResultSet(listOf(row), width)
            rs.next()
            consumer(rs)
            n++
        }
        return n
    }
}

internal class DummyConnection : DbConnection {
    override fun createStatement(): DbStatement = error("not used")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = error("not used")
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) {}
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = false
    override fun close() {}
}

class NativeSqlEngineSmokeTest {
    @Test
    fun testQueryAndSave() {
        val executor = SmileExecutor()
        val client = newKSqlClient {
            setConnectionProvider { DummyConnection() }
            setExecutor(executor)
        }
        executor.rows = listOf(listOf(1L, "A"))
        executor.width = 2
        val list = client.createQuery(CommonSqlBook::class) {
            where(table.bookName eq "A")
            select(table.fetchBy { bookName() })
        }.execute()
        assertEquals(1, list.size)
        assertEquals(1L, list[0].bookId)
        assertEquals("A", list[0].bookName)
        assertTrue(executor.commands.last().sql.contains("where"))
        assertTrue(executor.commands.last().sql.contains("COMMON_SQL_BOOK"))

        val book = CommonSqlBook {
            bookId = 2L
            bookName = "B"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        val result = client.save(book)
        assertEquals(2L, result.originalEntity.bookId)
        assertEquals(1, result.totalAffectedRowCount)
        assertTrue(executor.commands.last().sql.contains("COMMON_SQL_BOOK"))
    }

    @Test
    fun testFetchReferenceAndMutations() {
        val executor = SmileExecutor()
        val client = newKSqlClient {
            setConnectionProvider { DummyConnection() }
            setExecutor(executor)
        }
        executor.rows = listOf(listOf(1L, 10L, "S"))
        executor.width = 3
        val books = client.createQuery(CommonSqlBook::class) {
            select(table.fetchBy {
                store(org.babyfish.jimmer.sql.fetcher.ReferenceFetchType.JOIN_ALWAYS) { storeName() }
            })
        }.execute()
        assertEquals(1, books.size)
        assertEquals(1L, books[0].bookId)
        assertEquals(10L, books[0].store?.storeId)
        assertEquals("S", books[0].store?.storeName)
        assertTrue(executor.commands.last().sql.contains("join COMMON_SQL_STORE"))
        assertTrue(executor.commands.last().sql.contains("tb_1_.STORE_ID = tb_2_.STORE_ID"))

        val updated = client.createUpdate(CommonSqlBook::class) {
            set(table.bookName, "X")
            where(table.bookId eq 1L)
        }.execute()
        assertEquals(1, updated)
        assertTrue(executor.commands.last().sql.startsWith("update COMMON_SQL_BOOK"))
        assertTrue(executor.commands.last().sql.contains("BOOK_NAME = ?"))

        val deleted = client.createDelete(CommonSqlBook::class) {
            where(table.bookId eq 1L)
        }.execute()
        assertEquals(1, deleted)
        assertTrue(executor.commands.last().sql.startsWith("update COMMON_SQL_BOOK"))

        executor.rows = listOf(listOf(1L, "A", 1, null, "ACTIVE"))
        executor.width = 5
        val found = client.entities.findById(CommonSqlBook::class, 1L)
        assertEquals(1L, found?.bookId)
        assertEquals("A", found?.bookName)

        executor.rows = listOf(listOf(1L, 10L))
        executor.width = 2
        val lazyBook = CommonSqlBook { bookId = 1L; bookName = "A"; bookEdition = 1; bookState = CommonSqlBookState.ACTIVE }
        val loadedStores = client.loaders.batchLoad(CommonSqlBook::store, listOf(lazyBook))
        assertEquals(10L, loadedStores[lazyBook]?.storeId)
    }


    @Test
    fun testBaseQueryInsertUpsertAndSubQuery() {
        val executor = SmileExecutor()
        val client = newKSqlClient {
            setConnectionProvider { DummyConnection() }
            setExecutor(executor)
        }
        val source = client.createBaseQuery(CommonSqlBook::class) {
            where(table.bookId gt 0L)
            select(table)
        }.asBaseTable()
        val inserted = client.createInsert(CommonSqlBook::class, source) {
            set(table.bookId, sourceTable.bookId)
            set(table.bookName, sourceTable.bookName)
            set(table.bookEdition, sourceTable.bookEdition)
            set(table.bookState, sourceTable.bookState)
        }.execute()
        assertEquals(1, inserted)
        val insertSql = executor.commands.last().sql
        assertTrue(insertSql.contains("insert into COMMON_SQL_BOOK"), insertSql)
        assertTrue(insertSql.contains("select"), insertSql)
        assertTrue(insertSql.contains("from COMMON_SQL_BOOK tb_2_"), insertSql)

        val upsert = client.createUpsert(CommonSqlBook::class, source) {
            key(table.bookId, sourceTable.bookId)
            merge(table.bookName, sourceTable.bookName)
            updateWhere(table.bookEdition eq 1)
        }.execute()
        assertEquals(1, upsert)
        val upsertSql = executor.commands.last().sql
        assertTrue(upsertSql.contains("on conflict (BOOK_ID)"), upsertSql)
        assertTrue(upsertSql.contains("do update set BOOK_NAME"), upsertSql)
        assertTrue(upsertSql.contains("where"), upsertSql)

        val subquery = client.createQuery(CommonSqlBook::class) {
            where(table.bookId.valueIn(subQuery(CommonSqlBook::class) {
                select(table.bookId)
            }))
            select(table.bookId)
        }
        executor.rows = listOf(listOf(1L))
        executor.width = 1
        assertEquals(listOf(1L), subquery.execute())
        val subSql = executor.commands.last().sql
        assertTrue(subSql.contains("in (select tb_2_.BOOK_ID from COMMON_SQL_BOOK tb_2_"), subSql)
    }


    @Test
    fun testQueryHintUnionPageAndUpdateReturning() {
        val executor = SmileExecutor()
        val client = newKSqlClient {
            setConnectionProvider { DummyConnection() }
            setExecutor(executor)
        }
        executor.rows = listOf(listOf(1L))
        executor.width = 1
        val hinted = client.createQuery(CommonSqlBook::class) {
            select(table.bookId)
        }.hint("INDEX(tb_1_)").execute()
        assertEquals(listOf(1L), hinted)
        assertTrue(executor.commands.last().sql.contains("/*+ INDEX(tb_1_) */"))

        val q1 = client.createQuery(CommonSqlBook::class) { select(table.bookId) }
        val q2 = client.createQuery(CommonSqlBook::class) { select(table.bookId) }
        val union = (q1 union q2).execute()
        assertEquals(listOf(1L), union)
        assertTrue(executor.commands.last().sql.contains(" union "), executor.commands.last().sql)

        executor.rows = listOf(listOf(1L, 1L), listOf(2L, 1L))
        executor.width = 2
        val page = client.createQuery(CommonSqlBook::class) {
            select(table.bookId)
            select(table.bookEdition)
        }.fetchPage(0, 10)
        assertEquals(2, page.rows.size)

        executor.rows = listOf(listOf("A"))
        executor.width = 1
        val updated = client.createUpdateReturning(CommonSqlBook::class) {
            set(table.bookName, "X")
            where(table.bookId eq 1L)
            returning(table.bookName)
        }.execute()
        assertEquals(listOf("A"), updated)
        assertTrue(executor.commands.last().sql.contains("select"), executor.commands.last().sql)
        val updateSql = executor.commands[executor.commands.size - 2].sql
        assertTrue(updateSql.contains("BOOK_ID = ?"), updateSql)

        val example = example(CommonSqlBook {
            bookId = 1L
            bookName = "A"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        })
        executor.rows = listOf(listOf(1L, "A"))
        executor.width = 2
        val found = client.entities.findByExample(example, emptyFetcher().add("bookName"))
        assertEquals(1, found.size)
        assertTrue(executor.commands.last().sql.contains("BOOK_NAME = ?"))
    }

    private fun emptyFetcher(): org.babyfish.jimmer.sql.fetcher.Fetcher<CommonSqlBook> =
        org.babyfish.jimmer.sql.fetcher.Fetchers.of(ImmutableType.get(CommonSqlBook::class))

}
