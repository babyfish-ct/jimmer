package org.babyfish.jimmer.sql.db.k8c

import org.babyfish.jimmer.sql.db.DbType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class K8cDriverSmokeTest {

    @Test
    fun testSqliteCrudAndTransactions() {
        val provider = k8cTestConnectionProvider("k8c:sqlite:///:memory:")
        val con = provider.openConnection()
        try {
            con.prepareStatement(
                "create table K8C_TEST (ID BIGINT PRIMARY KEY, NAME VARCHAR(64), AMOUNT DOUBLE)"
            ).executeUpdate()

            val insert = con.prepareStatement(
                "insert into K8C_TEST (ID, NAME, AMOUNT) values (?, ?, ?)"
            )
            insert.bind(1, 1L, DbType.LONG)
            insert.bind(2, "Alice", DbType.STRING)
            insert.bind(3, 12.5, DbType.DOUBLE)
            assertEquals(1, insert.executeUpdate())
            insert.clearParameters()
            insert.bind(1, 2L, DbType.LONG)
            insert.bind(2, "Bob", DbType.STRING)
            insert.bind(3, null, DbType.DOUBLE)
            assertEquals(1, insert.executeUpdate())

            val query = con.prepareStatement("select ID, NAME, AMOUNT from K8C_TEST order by ID")
            val rs = query.executeQuery()
            val rows = mutableListOf<Triple<Long, String, Double?>>()
            while (rs.next()) {
                rows.add(Triple(rs.get(1) as Long, rs.get(2) as String, rs.get(3) as? Double))
            }
            assertEquals(listOf(Triple(1L, "Alice", 12.5), Triple(2L, "Bob", null)), rows)
            assertEquals("NAME", rs.getMetaData().getColumnLabel(2))
            assertTrue(rs.wasNull())
            rs.close()
            query.close()

            con.setAutoCommit(false)
            con.prepareStatement("update K8C_TEST set NAME = ? where ID = ?").apply {
                bind(1, "Changed", DbType.STRING)
                bind(2, 1L, DbType.LONG)
                assertEquals(1, executeUpdate())
                close()
            }
            con.rollback()
            con.setAutoCommit(true)

            val check = con.prepareStatement("select NAME from K8C_TEST where ID = ?").apply {
                bind(1, 1L, DbType.LONG)
            }
            val checkRs = check.executeQuery()
            assertTrue(checkRs.next())
            assertEquals("Alice", checkRs.get(1))
            checkRs.close()
            check.close()
            assertFalse(con.isClosed())
        } finally {
            con.close()
        }
        assertTrue(con.isClosed())
    }

    @Test
    fun testSqliteSavepointAndRawStatement() {
        val con = k8cTestConnectionProvider("k8c:sqlite:///:memory:").openConnection()
        try {
            assertFalse(con.createStatement().execute("create table S (ID BIGINT PRIMARY KEY, V VARCHAR(16))"))
            assertEquals(
                1,
                con.prepareStatement("insert into S (ID, V) values (?, ?)").apply {
                    bind(1, 1L, DbType.LONG)
                    bind(2, "v1", DbType.STRING)
                }.executeUpdate()
            )
            con.setAutoCommit(false)
            con.prepareStatement("update S set V = ? where ID = ?").apply {
                bind(1, "v2", DbType.STRING)
                bind(2, 1L, DbType.LONG)
                executeUpdate()
                close()
            }
            val sp = con.setSavepoint()
            con.prepareStatement("update S set V = ? where ID = ?").apply {
                bind(1, "v3", DbType.STRING)
                bind(2, 1L, DbType.LONG)
                executeUpdate()
                close()
            }
            con.rollback(sp!!)
            con.releaseSavepoint(sp!!)
            con.commit()
            con.setAutoCommit(true)
            val rs = con.prepareStatement("select V from S where ID = 1").executeQuery()
            assertTrue(rs.next())
            assertEquals("v2", rs.get(1))
            assertNull(rs.get(2))
        } finally {
            con.close()
        }
    }

    @Test
    fun testAllK8cProviderSchemesAreRegistered() {
        val urls = listOf(
            "k8c:sqlite:///:memory:",
            "k8c:postgresql://localhost:5432/db",
            "k8c:mysql://localhost:3306/db",
            "k8c:mariadb://localhost:3306/db"
        )
        for (url in urls) {
            assertTrue(k8cTestConnectionProvider(url) != null, url)
        }
    }
}
