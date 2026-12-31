package org.babyfish.jimmer.sql.client

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.NativeSqlClientImpl
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbResultSetMetaData
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.dialect.DefaultDialect
import org.babyfish.jimmer.sql.dialect.H2Dialect
import org.babyfish.jimmer.sql.dialect.MariaDbDialect
import org.babyfish.jimmer.sql.dialect.MySql5Dialect
import org.babyfish.jimmer.sql.dialect.MySqlDialect
import org.babyfish.jimmer.sql.dialect.OracleDialect
import org.babyfish.jimmer.sql.dialect.PostgresDialect
import org.babyfish.jimmer.sql.dialect.SQLiteDialect
import org.babyfish.jimmer.sql.dialect.SqlServerDialect
import org.babyfish.jimmer.sql.dialect.TiDBDialect
import org.babyfish.jimmer.sql.dialect.sql.H2SqlDialect
import org.babyfish.jimmer.sql.event.TriggerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame


private class TestDbConnection : DbConnection {
    var closed = false
    var autoCommit = true
    var committed = false
    var rolledBack = false
    var autoCommitRestored = false
    override fun createStatement(): DbStatement = error("not used")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = error("not used")
    override fun commit() { committed = true }
    override fun rollback() { rolledBack = true }
    override fun setAutoCommit(autoCommit: Boolean) {
        if (this.autoCommit == false && autoCommit) autoCommitRestored = true
        this.autoCommit = autoCommit
    }
    override fun getAutoCommit(): Boolean = autoCommit
    override fun isClosed(): Boolean = closed
    override fun close() { closed = true }
}

private class TestDbResultSet(private val rows: List<List<Any?>>) : DbResultSet {
    private var index = -1
    private var current: List<Any?> = emptyList()
    override fun next(): Boolean {
        index++
        if (index >= rows.size) return false
        current = rows[index]
        return true
    }
    override fun get(index: Int): Any? = current[index - 1]
    override fun get(name: String): Any? = error("not used")
    override fun wasNull(): Boolean = false
    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = rows.firstOrNull()?.size ?: 0
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = DbType.STRING
    }
    override fun close() = Unit
}

private class TestDbExecutor : DbExecutor {
    var updates = 0
    var queries = 0
    override fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? {
        queries++
        val resultSet = TestDbResultSet(listOf(listOf("a", 1)))
        resultSet.next()
        return mapper(resultSet)
    }
    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        updates += command.parameters.size + 1
        return updates
    }
    override fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int {
        queries++
        val rs = TestDbResultSet(listOf(listOf("x"), listOf("y")))
        while (rs.next()) consumer(rs)
        return 2
    }
}

class NativeSqlClientBuilderTest {

    @Test
    fun testNativeClientBuilderAndPreview() {
        val dialect = H2SqlDialect()
        val client = SqlClient.newBuilder()
            .setMicroServiceName("native-svc")
            .setDialect(dialect)
            .setTriggerType(TriggerType.BINLOG_ONLY)
            .setDefaultBatchSize(32)
            .setMaxCommandSize(256)
            .setSqlLoggingEnabled(true)
            .setPrettySql(false)
            .build()
        assertIs<NativeSqlClientImpl>(client)
        assertIs<org.babyfish.jimmer.sql.runtime.SqlClientImplementor>(client)
        assertEquals("native-svc", client.microServiceName)
        assertSame(dialect, client.dialect)
        assertEquals(32, client.configuration.defaultBatchSize)
        assertEquals(256, client.configuration.maxCommandSize)
        val preview = client.preview(
            SqlCommand(
                "select * from book where id = ?",
                listOf(SqlParameter(1, 9L, DbType.LONG))
            )
        )
        assertEquals("select * from book where id = 9", preview.formattedSql)
    }

    @Test
    fun testInvalidBatchSizeAndMissingExecutionDriver() {
        assertFailsWith<IllegalArgumentException> {
            SqlClient.newBuilder().setDefaultBatchSize(0)
        }
        val client = SqlClient.newBuilder().build()
        assertEquals("select 1", client.preview(SqlCommand("select 1")).formattedSql)
        assertFailsWith<IllegalStateException> {
            CommonSqlClient(client.configuration).executeUpdate(SqlCommand("delete from t"))
        }
    }
    @Test
    fun testNativeClientExecutesThroughInjectedDbExecutor() {
        val connection = TestDbConnection()
        val executor = TestDbExecutor()
        val client = SqlClient.newBuilder()
            .setConnectionProvider(DbConnectionProvider { connection })
            .setExecutor(executor)
            .build()

        assertEquals(1, client.executeUpdate(SqlCommand("delete from t")))
        val queried = client.executeQuery(SqlCommand("select 1")) { rs ->
            assertEquals("a", rs.get(1))
            assertEquals(1, rs.get(2))
            "ok"
        }
        assertEquals("ok", queried)
        assertEquals(listOf("x", "y").size, client.executeQueryList(SqlCommand("select x")) { rs -> rs.get(1) }.size)
        assertEquals(2, executor.queries)
        assertEquals(true, connection.closed)
    }

    @Test
    fun testNativeClientTransactionCommitAndRollback() {
        val connection = TestDbConnection()
        val client = SqlClient.newBuilder()
            .setConnectionProvider(DbConnectionProvider { connection })
            .build()
        val value = client.transaction { con ->
            assertIs<TestDbConnection>(con)
            assertEquals(false, con.getAutoCommit())
            "committed"
        }
        assertEquals("committed", value)
        assertEquals(true, connection.committed)
        assertEquals(true, connection.autoCommitRestored)
        assertEquals(true, connection.closed)

        val failingConnection = TestDbConnection()
        val failingClient = SqlClient.newBuilder()
            .setConnectionProvider(DbConnectionProvider { failingConnection })
            .build()
        assertFailsWith<IllegalArgumentException> {
            failingClient.transaction {
                throw IllegalArgumentException("boom")
            }
        }
        assertEquals(true, failingConnection.rolledBack)
        assertEquals(false, failingConnection.committed)
        assertEquals(true, failingConnection.autoCommitRestored)
        assertEquals(true, failingConnection.closed)
    }

    @Test
    fun testNativeSelectUsesCommonSelectBuilder() {
        val connection = TestDbConnection()
        val client = SqlClient.newBuilder()
            .setDialect(H2SqlDialect())
            .setConnectionProvider(DbConnectionProvider { connection })
            .setExecutor(TestDbExecutor())
            .build()
        val query = SelectQueryBuilder(listOf(org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>("x")))
        query.from("t")
        assertEquals(listOf(listOf("x"), listOf("y")), client.select(query))
        assertEquals(true, connection.closed)
    }
    @Test
    fun testAllNativeLegacyDialectFacadesDelegateToSqlDialects() {
        val cases = listOf(
            DefaultDialect() to "default",
            H2Dialect() to "h2",
            MySqlDialect() to "mysql",
            MySql5Dialect() to "mysql5",
            MariaDbDialect() to "mariadb",
            PostgresDialect() to "postgresql",
            SQLiteDialect() to "sqlite",
            OracleDialect() to "oracle",
            SqlServerDialect() to "sqlserver",
            TiDBDialect() to "tidb"
        )
        for ((dialect, expectedName) in cases) {
            assertEquals(expectedName, dialect.name)
            assertEquals(dialect.quoteIdentifier("x"), (dialect as org.babyfish.jimmer.sql.dialect.sql.SqlDialect).quoteIdentifier("x"))
        }
        assertEquals("`book`", MySqlDialect().quoteIdentifier("book"))
        assertEquals("\"book\"", PostgresDialect().quoteIdentifier("book"))
        assertEquals("select 1 limit ?, ?", MySqlDialect().paginate(SqlCommand("select 1"), 10, 20).sql)
    }
}

class NativeDialectFacadeTest {
    @Test
    fun testLegacyDialectFacadeInBuilder() {
        val client = SqlClient.newBuilder().setDialect(H2Dialect()).build()
        assertEquals("h2", client.dialect.name)
        assertEquals("h2", (client as NativeSqlClientImpl).configuration.dialect.name)
        assertEquals("sqlserver", org.babyfish.jimmer.sql.dialect.SqlServerDialect().name)
    }

    @Test
    fun testIdGeneratorAndDraftInterceptorConfiguration() {
        val generator = object : IdGenerator {}
        val interceptor = object : DraftInterceptor<Any, Draft> {}
        val client = SqlClient.newBuilder()
            .setIdGenerator(generator)
            .setIdGenerator(String::class, generator)
            .addDraftInterceptor(interceptor)
            .addDraftInterceptor(null)
            .addDraftInterceptors(interceptor)
            .addDraftInterceptors(listOf(interceptor))
            .build()
        assertEquals(generator, client.configuration.idGeneratorMap[null])
        assertEquals(
            generator,
            client.configuration.idGeneratorMap[platformClassOf(String::class)]
        )
        assertEquals(
            listOf(interceptor, interceptor, interceptor),
            client.configuration.draftInterceptors
        )
    }
}
