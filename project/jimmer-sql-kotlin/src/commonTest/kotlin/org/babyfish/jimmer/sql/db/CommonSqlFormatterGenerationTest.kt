package org.babyfish.jimmer.sql.db

import kotlin.test.Test
import kotlin.test.assertEquals

class CommonSqlFormatterGenerationTest {

    @Test
    fun testFormatQueryWithQuotedQuestionMarksAndParameters() {
        val command = SqlCommand(
            "select '?' as q1, \"?\" as q2, `?` as q3, 'O''Reilly ?' as q4, ? as p",
            listOf(SqlParameter(1, 42L, DbType.LONG))
        )
        assertEquals(
            "select '?' as q1, \"?\" as q2, `?` as q3, 'O''Reilly ?' as q4, 42 as p",
            SqlFormatter.format(command)
        )
    }

    @Test
    fun testFormatUpdateAndDeleteStatements() {
        val update = SqlCommand(
            "update BOOK set NAME = ?, EDITION = ? where ID = ?",
            listOf(
                SqlParameter(1, "O'Reilly", DbType.STRING),
                SqlParameter(2, 2, DbType.INT),
                SqlParameter(3, 1L, DbType.LONG)
            )
        )
        assertEquals(
            "update BOOK set NAME = 'O''Reilly', EDITION = 2 where ID = 1",
            SqlFormatter.format(update)
        )
        val delete = SqlCommand(
            "delete from BOOK where NAME = ? and ID <> ?",
            listOf(
                SqlParameter(1, "A", DbType.STRING),
                SqlParameter(2, 9L, DbType.LONG)
            )
        )
        assertEquals(
            "delete from BOOK where NAME = 'A' and ID <> 9",
            SqlFormatter.format(delete)
        )
    }

    @Test
    fun testFormatTupleAndInParameters() {
        val command = SqlCommand(
            "select * from BOOK where (NAME, EDITION) in ((?, ?), (?, ?))",
            listOf(
                SqlParameter(1, "SQL", DbType.STRING),
                SqlParameter(2, 1, DbType.INT),
                SqlParameter(3, "Kotlin", DbType.STRING),
                SqlParameter(4, 2, DbType.INT)
            )
        )
        assertEquals(
            "select * from BOOK where (NAME, EDITION) in (('SQL', 1), ('Kotlin', 2))",
            SqlFormatter.format(command)
        )
    }

    @Test
    fun testFormatNullsBooleansAndBytes() {
        val command = SqlCommand(
            "select ?, ?, ?, ?, ?",
            listOf(
                SqlParameter(1, null, DbType.STRING),
                SqlParameter(2, true, DbType.BOOLEAN),
                SqlParameter(3, false, DbType.BOOLEAN),
                SqlParameter(4, byteArrayOf(0x0f, 0xa0.toByte()), DbType.BYTES),
                SqlParameter(5, 'x', DbType.STRING)
            )
        )
        assertEquals(
            "select null, true, false, '0x0fa0', 'x'",
            SqlFormatter.format(command)
        )
    }

    @Test
    fun testPrettyFormattingAndUnboundPlaceholders() {
        val command = SqlCommand(
            "select a, b, c from T where id = ? and flag = ?",
            listOf(
                SqlParameter(1, 7L, DbType.LONG)
            )
        )
        assertEquals(
            "select a,\n  b,\n  c from T where id = 7 and flag = ?",
            SqlFormatter.formatPretty(command)
        )
        assertEquals(
            "select a, b from T where id = ?",
            SqlFormatter.format(SqlCommand("select a, b from T where id = ?"))
        )
    }
}
