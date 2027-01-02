package org.babyfish.jimmer.sql.kt.common.model

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.expr.ColumnExpression
import org.babyfish.jimmer.sql.ast.expr.DeleteBuilder
import org.babyfish.jimmer.sql.ast.expr.Expressions
import org.babyfish.jimmer.sql.ast.expr.InsertBuilder
import org.babyfish.jimmer.sql.ast.expr.JoinKind
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.expr.UpdateBuilder
import org.babyfish.jimmer.sql.ast.expr.UpsertBuilder
import org.babyfish.jimmer.sql.ast.expr.eq
import org.babyfish.jimmer.sql.ast.expr.like
import org.babyfish.jimmer.sql.client.CommonSqlClient
import org.babyfish.jimmer.sql.client.SqlClientBuilder
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbResultSetMetaData
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.dialect.sql.H2SqlDialect
import org.babyfish.jimmer.sql.dialect.sql.MySqlSqlDialect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommonSqlGenerationTest {

    private fun bookType(): org.babyfish.jimmer.meta.ImmutableType {
        val book = new(CommonSqlBook::class).by {
            bookId = 1L
            bookName = "book"
            bookEdition = 1
            bookState = CommonSqlBookState.ACTIVE
        }
        return (book as ImmutableSpi).__type()
    }

    @Test
    fun testModelMetadataDrivesSqlGeneration() {
        val type = bookType()
        assertEquals(
            listOf("bookId", "bookName", "bookEdition", "bookDescription", "bookState", "store"),
            type.props.keys.toList()
        )
        val table = "COMMON_SQL_BOOK"
        val bookId = ColumnExpression<Long>("b.BOOK_ID", DbType.LONG)
        val bookName = ColumnExpression<String>("b.BOOK_NAME", DbType.STRING)
        val storeId = ColumnExpression<Long>("s.STORE_ID", DbType.LONG)
        val bookStoreId = ColumnExpression<Long>("b.STORE_ID", DbType.LONG)

        val select = SelectQueryBuilder(listOf(bookId, bookName))
            .from(table, "b")
            .join("COMMON_SQL_STORE", "s", JoinKind.LEFT, bookStoreId.eq(storeId))
            .where(bookName.like(Expressions.constant("%SQL%", DbType.STRING)))
            .orderBy(bookName)
            .limit(10L)
            .offset(20L)
            .build()
        assertEquals(
            "select b.BOOK_ID, b.BOOK_NAME from COMMON_SQL_BOOK b " +
                "left join COMMON_SQL_STORE s on (b.STORE_ID = s.STORE_ID) " +
                "where b.BOOK_NAME like ? order by b.BOOK_NAME asc limit ? offset ?",
            select.sql
        )
        assertEquals(listOf("%SQL%", 10L, 20L), select.parameters.map { it.value })
    }

    @Test
    fun testModelMutationSqlGeneration() {
        val bookId = ColumnExpression<Long>("BOOK_ID", DbType.LONG)
        val insert = InsertBuilder(
            "COMMON_SQL_BOOK",
            listOf("BOOK_ID", "BOOK_NAME", "BOOK_EDITION", "BOOK_STATE"),
            listOf(
                Expressions.constant(1L, DbType.LONG),
                Expressions.constant("SQL", DbType.STRING),
                Expressions.constant(2, DbType.INT),
                Expressions.constant("ACTIVE", DbType.STRING)
            )
        ).returning("BOOK_ID").build()
        assertEquals(
            "insert into COMMON_SQL_BOOK (BOOK_ID, BOOK_NAME, BOOK_EDITION, BOOK_STATE) " +
                "values (?, ?, ?, ?) returning BOOK_ID",
            insert.sql
        )
        assertEquals(listOf(1L, "SQL", 2, "ACTIVE"), insert.parameters.map { it.value })

        val update = UpdateBuilder("COMMON_SQL_BOOK")
            .set("BOOK_NAME", Expressions.constant("Changed", DbType.STRING))
            .where(bookId.eq(Expressions.constant(1L, DbType.LONG)))
            .returning("BOOK_NAME")
            .build()
        assertEquals(
            "update COMMON_SQL_BOOK set BOOK_NAME = ? where (BOOK_ID = ?) returning BOOK_NAME",
            update.sql
        )
        assertEquals(listOf("Changed", 1L), update.parameters.map { it.value })

        val delete = DeleteBuilder("COMMON_SQL_BOOK")
            .where(bookId.eq(Expressions.constant(1L, DbType.LONG)))
            .returning("BOOK_ID")
            .build()
        assertEquals(
            "delete from COMMON_SQL_BOOK where (BOOK_ID = ?) returning BOOK_ID",
            delete.sql
        )
        assertEquals(listOf(1L), delete.parameters.map { it.value })

        val upsert = UpsertBuilder(
            "COMMON_SQL_BOOK",
            listOf("BOOK_ID"),
            listOf("BOOK_ID", "BOOK_NAME"),
            listOf(Expressions.constant(1L, DbType.LONG), Expressions.constant("SQL", DbType.STRING)),
            listOf("BOOK_NAME" to Expressions.constant("Updated", DbType.STRING))
        ).build()
        assertEquals(
            "insert into COMMON_SQL_BOOK (BOOK_ID, BOOK_NAME) values (?, ?) " +
                "on conflict (BOOK_ID) do update set BOOK_NAME = ?",
            upsert.sql
        )
        assertEquals(listOf(1L, "SQL", "Updated"), upsert.parameters.map { it.value })
    }

    @Test
    fun testDialectPreviewAndGeneratedExecutionFlow() {
        val bookName = ColumnExpression<String>("BOOK_NAME", DbType.STRING)
        val bookId = ColumnExpression<Long>("BOOK_ID", DbType.LONG)
        val queryBuilder = SelectQueryBuilder(listOf(bookName, bookId))
            .from("COMMON_SQL_BOOK")
            .where(bookName.eq(Expressions.constant("SQL", DbType.STRING)))
        val query = queryBuilder.build()
        val h2 = H2SqlDialect()
        val paged = h2.paginate(query, 1, 2)
        assertEquals(
            "select BOOK_NAME, BOOK_ID from COMMON_SQL_BOOK where (BOOK_NAME = ?) limit ? offset ?",
            paged.sql
        )
        assertEquals(listOf("SQL", 1L, 2L), paged.parameters.map { it.value })

        val executor = RecordingExecutor()
        val connection = RecordingConnection()
        val client = CommonSqlClient(
            SqlClientBuilder()
                .dialect(MySqlSqlDialect())
                .prettySql(true)
                .executor(executor)
                .connectionProvider { connection }
                .build()
        )
        val preview = client.preview(query)
        assertEquals(
            "select BOOK_NAME,\n  BOOK_ID from COMMON_SQL_BOOK where (BOOK_NAME = 'SQL')",
            preview.formattedSql
        )
        assertEquals(query.sql, preview.sql)
        assertTrue(preview.parameters.isNotEmpty())

        val updated = client.executeUpdate(
            UpdateBuilder("COMMON_SQL_BOOK")
                .set("BOOK_NAME", Expressions.constant("Changed", DbType.STRING))
                .where(bookName.eq(Expressions.constant("SQL", DbType.STRING)))
        )
        assertEquals(3, updated)
        assertEquals(1, executor.commands.size)
        assertEquals(
            "update COMMON_SQL_BOOK set BOOK_NAME = ? where (BOOK_NAME = ?)",
            executor.commands[0].sql
        )
        assertEquals(listOf("Changed", "SQL"), executor.commands[0].parameters.map { it.value })
        assertTrue(connection.closed)

        val selected = client.select(queryBuilder)
        assertEquals(listOf(listOf("SQL", 2L)), selected)
        assertEquals(2, executor.commands.size)
        assertTrue(connection.closed)
        assertEquals(2, connection.closeCount)
    }
}

private class RecordingConnection : DbConnection {
    var closed: Boolean = false
    var closeCount: Int = 0

    override fun createStatement(): DbStatement = unsupported()
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = unsupported()
    override fun commit() {
        unsupported<Unit>()
    }

    override fun rollback() {
        unsupported<Unit>()
    }

    override fun setAutoCommit(autoCommit: Boolean) {
        unsupported<Unit>()
    }

    override fun getAutoCommit(): Boolean = false

    override fun isClosed(): Boolean = closed

    override fun close() {
        closed = true
        closeCount++
    }
}

private fun <T> unsupported(): T = throw UnsupportedOperationException()

private class RecordingExecutor : DbExecutor {
    val commands = mutableListOf<SqlCommand>()

    override fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? = unsupported()

    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        commands += command
        return 3
    }

    override fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int {
        commands += command
        consumer(FakeResultSet())
        return 1
    }
}

private class FakeResultSet : DbResultSet {
    private var row = -1
    private val values = listOf("SQL", 2L)

    override fun next(): Boolean {
        row++
        return row < 1
    }

    override fun get(index: Int): Any? = values[index - 1]

    override fun get(name: String): Any? = values[0]

    override fun wasNull(): Boolean = false

    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = values.size
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = if (index == 1) DbType.STRING else DbType.LONG
    }

    override fun close() {}
}
