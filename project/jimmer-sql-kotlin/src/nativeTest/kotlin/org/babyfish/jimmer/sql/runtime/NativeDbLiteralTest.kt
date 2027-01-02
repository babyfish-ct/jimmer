package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.platformClassOf

private class DbLiteralModel

class NativeDbLiteralTest {
    @Test
    fun testNullAndValueLiteralRendering() {
        val nullLiteral = DbLiteral.DbNull(platformClassOf(String::class))
        val builder = StringBuilder()
        nullLiteral.renderValue(builder)
        assertEquals("null", builder.toString())
        assertEquals("<null: kotlin.String>", StringBuilder().also(nullLiteral::renderToComment).toString())
        assertNull(DbLiteral.unwrap(nullLiteral))

        val type = ImmutableType.newBuilder("1", DbLiteralModel::class)
            .id(0, "id", Int::class)
            .add(1, "title", ImmutablePropCategory.SCALAR, String::class, true)
            .build()
        val prop = type.props.getValue("title")
        val valueLiteral = DbLiteral.DbValue(prop, "a'b", false)
        val valueBuilder = StringBuilder()
        valueLiteral.renderValue(valueBuilder)
        assertEquals("'a''b'", valueBuilder.toString())
        assertEquals("a'b", DbLiteral.unwrap(valueLiteral))
        assertEquals(valueLiteral, DbLiteral.DbValue(prop, "a'b", false))
        assertEquals("a'b", StringBuilder().also(valueLiteral::renderToComment).toString())
    }
}
