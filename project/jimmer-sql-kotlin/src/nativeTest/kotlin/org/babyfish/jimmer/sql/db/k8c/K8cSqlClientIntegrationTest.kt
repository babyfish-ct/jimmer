package org.babyfish.jimmer.sql.db.k8c

import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.cfg.newKSqlClient
import org.babyfish.jimmer.sql.kt.common.model.*
import org.babyfish.jimmer.sql.dialect.SQLiteDialect
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class K8cSqlClientIntegrationTest {

    private fun url(): String {
        val id = Random.nextInt(1, Int.MAX_VALUE)
        return "k8c:sqlite:////tmp/jimmer_k8c_$id.db"
    }

    @Test
    fun testRealSqliteQueryAndMutations() {
        val provider = k8cTestConnectionProvider(url())
        val setup = provider.openConnection()
        try {
            setup.prepareStatement(
                "create table COMMON_SQL_BOOK (" +
                    "BOOK_ID BIGINT PRIMARY KEY, " +
                    "BOOK_NAME VARCHAR(255) NOT NULL, " +
                    "BOOK_EDITION INT NOT NULL, " +
                    "BOOK_DESCRIPTION VARCHAR(255), " +
                    "BOOK_STATE VARCHAR(32) NOT NULL, " +
                    "STORE_ID BIGINT)"
            ).executeUpdate()
            setup.prepareStatement(
                "create table COMMON_SQL_STORE (" +
                    "STORE_ID BIGINT PRIMARY KEY, " +
                    "STORE_NAME VARCHAR(255), " +
                    "STORE_CITY VARCHAR(255))"
            ).executeUpdate()
        } finally {
            setup.close()
        }

        val client = newKSqlClient {
            setDialect(SQLiteDialect())
            setConnectionProvider(provider)
        }
        val book = CommonSqlBook {
            bookId = 1L
            bookName = "A"
            bookEdition = 2
            bookDescription = "hello"
            bookState = CommonSqlBookState.ACTIVE
        }
        val saveResult = client.save(book)
        assertEquals(1, saveResult.totalAffectedRowCount)

        val books = client.createQuery(CommonSqlBook::class) {
            where(table.bookName eq "A")
            select(table.fetchBy {
                bookName()
                bookEdition()
                bookDescription()
                bookState()
            })
        }.execute()
        assertEquals(1, books.size)
        assertEquals(1L, books[0].bookId)
        assertEquals("A", books[0].bookName)
        assertEquals(2, books[0].bookEdition)
        assertEquals(CommonSqlBookState.ACTIVE, books[0].bookState)
        assertEquals("hello", books[0].bookDescription)

        val updated = client.createUpdate(CommonSqlBook::class) {
            set(table.bookName, "B")
            where(table.bookId eq 1L)
        }.execute()
        assertEquals(1, updated)

        val renamed = client.createQuery(CommonSqlBook::class) {
            where(table.bookName eq "B")
            select(table.bookId)
        }.execute()
        assertEquals(listOf(1L), renamed)

        val deleted = client.createDelete(CommonSqlBook::class) {
            where(table.bookId eq 1L)
        }.execute()
        assertEquals(1, deleted)
        val remaining = client.createQuery(CommonSqlBook::class) {
            select(table.bookId)
        }.execute()
        assertEquals(emptyList(), remaining)
    }
}
