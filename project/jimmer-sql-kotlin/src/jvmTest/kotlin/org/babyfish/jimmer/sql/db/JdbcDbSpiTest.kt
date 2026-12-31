package org.babyfish.jimmer.sql.db

import org.babyfish.jimmer.sql.db.jdbc.JdbcConnectionProvider
import org.babyfish.jimmer.sql.db.jdbc.JdbcDbConnection
import org.babyfish.jimmer.sql.db.jdbc.JdbcDbExecutor
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JdbcDbSpiTest {

    private fun openConnection(): DbConnection {
        val name = "jpeg_db_spi_" + UUID.randomUUID().toString().replace("-", "")
        return JdbcDbConnection(DriverManager.getConnection("jdbc:h2:mem:$name;DB_CLOSE_DELAY=-1"))
    }

    @Test
    fun testDdlUpdateQueryAndMetadata() {
        val connection = openConnection()
        val executor = JdbcDbExecutor()
        try {
            executor.executeUpdate(
                connection,
                SqlCommand("create table test_item(id bigint primary key, name varchar(100), flag boolean)")
            )
            executor.executeUpdate(
                connection,
                SqlCommand(
                    "insert into test_item(id, name, flag) values (?, ?, ?)",
                    listOf(
                        SqlParameter(1, 1L, DbType.LONG),
                        SqlParameter(2, "a", DbType.STRING),
                        SqlParameter(3, true, DbType.BOOLEAN)
                    )
                )
            )
            executor.executeUpdate(
                connection,
                SqlCommand(
                    "insert into test_item(id, name, flag) values (?, ?, ?)",
                    listOf(
                        SqlParameter(1, 2L, DbType.LONG),
                        SqlParameter(2, null, DbType.STRING),
                        SqlParameter(3, false, DbType.BOOLEAN)
                    )
                )
            )
            val total = executor.executeQuery(
                connection,
                SqlCommand("select count(*) from test_item")
            ) { results ->
                results.get(1) as Long
            }
            assertEquals(2L, total)

            val metaInfo = executor.executeQuery(
                connection,
                SqlCommand("select id, name, flag from test_item where id = ?", listOf(SqlParameter(1, 2L, DbType.LONG)))
            ) { results ->
                val metadata = results.getMetaData()
                assertEquals(3, metadata.getColumnCount())
                assertEquals("ID", metadata.getColumnLabel(1).uppercase())
                assertEquals(DbType.LONG, metadata.getColumnType(1))
                assertEquals(DbType.STRING, metadata.getColumnType(2))
                assertEquals(DbType.BOOLEAN, metadata.getColumnType(3))
                val id = results.get("id") as Long
                val name = results.get("name")
                assertTrue(results.wasNull())
                val flag = results.get("flag") as Boolean
                Triple(id, name, flag)
            }
            assertEquals(Triple(2L, null, false), metaInfo)

            val statement = connection.prepareStatement(
                "insert into test_item(id, name, flag) values (?, ?, ?)",
                generatedKeys = true
            )
            try {
                statement.bind(1, 3L, DbType.LONG)
                statement.bind(2, "generated", DbType.STRING)
                statement.bind(3, true, DbType.BOOLEAN)
                assertEquals(1, statement.executeUpdate())
                val keys = statement.getGeneratedKeys()
                try {
                    keys.next()
                } finally {
                    keys.close()
                }
            } finally {
                statement.close()
            }

            connection.setAutoCommit(false)
            executor.executeUpdate(
                connection,
                SqlCommand(
                    "insert into test_item(id, name, flag) values (?, ?, ?)",
                    listOf(
                        SqlParameter(1, 4L, DbType.LONG),
                        SqlParameter(2, "rollback", DbType.STRING),
                        SqlParameter(3, true, DbType.BOOLEAN)
                    )
                )
            )
            connection.rollback()
            connection.commit()
            connection.setAutoCommit(true)
            val afterRollback = executor.executeQuery(
                connection,
                SqlCommand("select count(*) from test_item where id = 4")
            ) { it.get(1) as Long }
            assertEquals(0L, afterRollback)

            val provider = JdbcConnectionProvider {
                DriverManager.getConnection("jdbc:h2:mem:provider_${UUID.randomUUID()};DB_CLOSE_DELAY=-1")
            }
            val providerConnection = provider.openConnection()
            try {
                executor.executeUpdate(providerConnection, SqlCommand("create table t(x int)"))
                executor.executeUpdate(providerConnection, SqlCommand("insert into t values (1)"))
                assertEquals(1, executor.executeUpdate(providerConnection, SqlCommand("update t set x = 2")))
            } finally {
                providerConnection.close()
            }
        } finally {
            connection.close()
            assertTrue(connection.isClosed())
        }
    }

    @Test
    fun testStatementAndErrors() {
        val connection = openConnection()
        try {
            val statement = connection.createStatement()
            try {
                assertFalse(statement.execute("create table x(a int)"))
                assertEquals(1, statement.executeUpdate("insert into x values (1)"))
            } finally {
                statement.close()
            }
            val ex = assertFailsWith<DbException> {
                JdbcDbExecutor().executeUpdate(connection, SqlCommand("select * from missing_table"))
            }
            assertTrue(ex.message!!.isNotEmpty())
        } finally {
            connection.close()
        }
    }
}
