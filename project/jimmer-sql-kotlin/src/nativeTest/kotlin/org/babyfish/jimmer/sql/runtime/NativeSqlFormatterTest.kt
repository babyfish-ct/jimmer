package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeSqlFormatterTest {

    @Test
    fun testSimpleAndPrettyFormatting() {
        val out = StringBuilder()
        SqlFormatter.SIMPLE.append(out, "select ? from t where x = ?", listOf("a", 2), listOf(7, 28))
        assertEquals("select 'a' from t where x = 2", out.toString())

        val pretty = StringBuilder()
        SqlFormatter.PRETTY.append(pretty, "select a, b from t", emptyList(), emptyList())
        assertEquals("select a,\n  b from t", pretty.toString())

        assertFalse(SqlFormatter.SIMPLE.isPretty)
        assertTrue(SqlFormatter.PRETTY.isPretty)
        assertTrue(SqlFormatter.INLINE_PRETTY.isPretty)
        assertEquals("", SqlFormatter.SIMPLE.indent)
        assertEquals("  ", SqlFormatter.pretty("  ", 0, 10).indent)
        assertEquals(1, SqlFormatter.pretty("", -1, 10).listParamCountInLine)
        assertTrue(SqlFormatter.SIMPLE == SqlFormatter.SIMPLE)
        assertTrue(SqlFormatter.SIMPLE.toString().contains("pretty=false"))
    }
}
