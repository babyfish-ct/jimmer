package org.babyfish.jimmer.sql.meta

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ColumnDefinitionTest {

    @Test
    fun testSingleColumn() {
        val column = SingleColumn("BOOK_ID", true, "bigint", "BIGINT")
        assertEquals("BOOK_ID", column.name)
        assertTrue(column.isForeignKey)
        assertFalse(column.isEmbedded)
        assertEquals("bigint", column.sqlElementType)
        assertEquals("BIGINT", column.sqlType)
        assertEquals(1, column.size())
        assertEquals("BOOK_ID", column.name(0))
        assertFailsWith<IndexOutOfBoundsException> { column.name(1) }
        assertEquals(0, column.index("BOOK_ID"))
        assertEquals(-1, column.index("OTHER"))
        assertEquals(0, column.indexByComparableIdentifier("`book_id`"))
        assertEquals(-1, column.indexByComparableIdentifier(null))
        assertEquals(setOf("BOOK_ID"), column.toColumnNames())
        assertEquals(listOf("BOOK_ID"), column.iterator().asSequence().toList())
        assertEquals(column, SingleColumn("BOOK_ID", true, null, null))
        assertEquals(column.hashCode(), SingleColumn("BOOK_ID", true, null, null).hashCode())
        assertNotEquals(column, SingleColumn("BOOK_ID", false, null, null))
        assertEquals(SingleColumn("ID", false, "", "").sqlElementType, null)
        assertEquals(SingleColumn("ID", false, "", "").sqlType, null)
    }

    @Test
    fun testMultipleJoinColumns() {
        val columns = MultipleJoinColumns(
            linkedMapOf("a" to "A", "b" to "B"),
            true,
            true
        )
        assertEquals(2, columns.size())
        assertTrue(columns.isEmbedded)
        assertTrue(columns.isForeignKey)
        assertEquals("a", columns.name(0))
        assertEquals("b", columns.name(1))
        assertEquals("A", columns.referencedName(0))
        assertEquals("B", columns.referencedName(1))
        assertEquals(1, columns.index("b"))
        assertEquals(1, columns.indexByComparableIdentifier("`B`"))
        assertEquals(setOf("A", "B"), columns.toColumnNames())
        assertEquals(listOf("a", "b"), columns.iterator().asSequence().toList())
        val same = MultipleJoinColumns(linkedMapOf("a" to "A", "b" to "B"), true, true)
        assertEquals(columns, same)
        assertEquals(columns.hashCode(), same.hashCode())
        assertNotEquals(columns, MultipleJoinColumns(linkedMapOf("a" to "A", "b" to "B"), true, false))

        val single = MultipleJoinColumns(linkedMapOf("a" to "A"), false, false)
        assertEquals(1, single.size())
        assertFalse(single.isEmbedded)
        assertFailsWith<IllegalArgumentException> {
            MultipleJoinColumns(linkedMapOf("a" to "A", "b" to "B"), false, false)
        }
    }
}
