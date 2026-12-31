package org.babyfish.jimmer.sql.db

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqlRenderCoreTest {

    @Test
    fun testParametersAndFragments() {
        val builder = SqlCommandBuilder()
            .append("select * from ").appendQualifiedName("public", "t_book")
            .space().append("where id = ").parameter(1L, DbType.LONG)
            .space().append("and name = ").parameter("x", DbType.STRING)
        val fragment = SqlCommandBuilder()
            .append("or code = ").parameter("c", DbType.STRING)
        builder.space().appendSql(fragment)
        val command = builder.build()
        assertEquals(
            "select * from public.t_book where id = ? and name = ? or code = ?",
            command.sql
        )
        assertEquals(3, command.parameters.size)
        assertEquals(1, command.parameters[0].index)
        assertEquals(1L, command.parameters[0].value)
        assertEquals(DbType.LONG, command.parameters[0].type)
        assertEquals("x", command.parameters[1].value)
        assertEquals("c", command.parameters[2].value)
        assertTrue(builder.length > 0)
        assertEquals(3, builder.parameterCount)
    }

    @Test
    fun testSqlTimeUnitAvailableCommon() {
        assertEquals(13, SqlTimeUnit.entries.size)
        assertEquals(SqlTimeUnit.SECONDS, SqlTimeUnit.entries[3])
    }

    @Test
    fun testRenderContextAndFormatter() {
        val context = SqlRenderContext("h2")
            .append("select * from t where id = ").bind(10L, DbType.LONG)
            .space().append("and name = ").bind("O'Reilly", DbType.STRING)
            .space().append("and flag = ").bind(true, DbType.BOOLEAN)
            .space().append("and value = null")
        val preview = context.preview()
        assertEquals(
            "select * from t where id = 10 and name = 'O''Reilly' and flag = true and value = null",
            preview.formattedSql
        )
        val fragment = SqlFragment("a = ? and b = ?", ParameterList.of(
            SqlParameter(1, 1, DbType.INT),
            SqlParameter(2, null, DbType.STRING)
        ))
        val second = SqlRenderContext().append("select ").appendFragment(fragment)
        assertEquals("select a = ? and b = ?", second.buildCommand().sql)
        assertEquals(2, second.buildCommand().parameters.size)
        assertEquals(2, second.parameterList.size)
        assertTrue(ParameterList.EMPTY.isEmpty())
        assertEquals("select id,\n  name", SqlFormatter.formatPretty(SqlCommand("select id, name")))
    }

    @Test
    fun testFormattingHelpers() {
        val builder = SqlCommandBuilder()
            .indent(2).append("select").newLine()
            .indent(3).append("1").space().append('+').space().append("1")
        assertEquals("    select\n      1 + 1", builder.toString())
    }
}

class PlatformDateCommonTest {
    @Test
    fun testPlatformDateToken() {
        val a = org.babyfish.jimmer.sql.compat.PlatformDate(1000L)
        val b = org.babyfish.jimmer.sql.compat.PlatformDate(2000L)
        assertTrue(a.getTime() == 1000L)
        assertTrue(a < b)
        assertEquals(a, org.babyfish.jimmer.sql.compat.PlatformDate(1000L))
    }
}
