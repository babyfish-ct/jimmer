package org.babyfish.jimmer.sql.meta

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class TemplateTest {

    @Test
    fun testFormulaTemplate() {
        val template = FormulaTemplate.of("coalesce(%alias.name, 'x')")
        assertEquals("coalesce(t.name, 'x')", template.toSql("t"))
        assertEquals(template, FormulaTemplate.of("coalesce(%alias.name, 'x')"))
        assertEquals(template.hashCode(), FormulaTemplate.of("coalesce(%alias.name, 'x')").hashCode())
        assertNotEquals(template, FormulaTemplate.of("%alias"))
        assertFailsWith<IllegalArgumentException> {
            FormulaTemplate.of("x")
        }
        assertFailsWith<IllegalArgumentException> {
            FormulaTemplate.of("")
        }
        assertFailsWith<IllegalArgumentException> {
            FormulaTemplate.of("%alias, %alias")
        }
        assertFailsWith<IllegalArgumentException> {
            template.toSql(null)
        }
        assertFailsWith<IllegalArgumentException> {
            template.toSql("")
        }
    }

    @Test
    fun testJoinTemplate() {
        val template = JoinTemplate.of("%alias.id = %target_alias.parent_id")
        assertEquals("a.id = b.parent_id", template.toSql("a", "b"))
        assertEquals(template, JoinTemplate.of("%alias.id = %target_alias.parent_id"))
        assertEquals(template.hashCode(), JoinTemplate.of("%alias.id = %target_alias.parent_id").hashCode())
        assertFailsWith<IllegalArgumentException> {
            JoinTemplate.of("%alias.id")
        }
        assertFailsWith<IllegalArgumentException> {
            JoinTemplate.of("%alias.id, %target_alias.id")
        }
    }

    @Test
    fun testPlaceholder() {
        val a = SqlTemplate.Placeholder("alias")
        val b = SqlTemplate.Placeholder("alias")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals("PlaceHolder{name='alias'}", a.toString())
        assertNotEquals(a, SqlTemplate.Placeholder("target_alias"))
    }
}
