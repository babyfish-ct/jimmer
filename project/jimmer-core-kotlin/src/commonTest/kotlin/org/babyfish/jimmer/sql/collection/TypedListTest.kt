package org.babyfish.jimmer.sql.collection

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TypedListTest {

    @Test
    fun testReadOperations() {
        val list = TypedList("VARCHAR", arrayOf("a", "b", "c"))
        assertEquals(3, list.size)
        assertEquals("a", list[0])
        assertEquals("c", list[2])
        assertTrue(list.contains("b"))
        assertTrue(list.containsAll(listOf("a", "c")))
        assertEquals(1, list.indexOf("b"))
        assertEquals(2, list.lastIndexOf("c"))
        assertEquals(-1, list.indexOf("x"))
        assertEquals("VARCHAR", list.sqlElementType)
        assertContentEquals(arrayOf<Any?>("a", "b", "c"), list.toArray())
        val dest = arrayOfNulls<String>(5)
        assertSame(dest, list.toArray(dest))
        assertEquals(listOf("a", "b", "c"), dest.slice(0..2))
        assertFailsWith<IndexOutOfBoundsException> { list[-1] }
        assertFailsWith<IndexOutOfBoundsException> { list[3] }
    }

    @Test
    fun testSubListAndIterators() {
        val list = TypedList("INTEGER", arrayOf(1, 2, 3, 4))
        val sub = list.subList(1, 3)
        assertEquals(listOf(2, 3), sub)
        assertEquals(listOf(2, 3), sub.toList())
        assertEquals(listOf(1, 2, 3, 4), list.toList())
        val iterator = list.iterator()
        assertEquals(1, iterator.next())
        assertEquals(2, iterator.next())
        val lit = list.listIterator(2)
        assertEquals(3, lit.next())
        assertEquals(2, lit.previousIndex())
        assertFailsWith<UnsupportedOperationException> { list.add(5) }
        assertFailsWith<UnsupportedOperationException> { list.removeAt(0) }
    }

    @Test
    fun testEqualityAndHashCode() {
        val list = TypedList("INTEGER", arrayOf(1, 2, 3))
        assertEquals(listOf(1, 2, 3), list)
        assertEquals(listOf(1, 2, 3).hashCode(), list.hashCode())
        assertEquals("[1, 2, 3]", list.toString())
    }

    @Test
    fun testEmpty() {
        val list = TypedList<Int>("INTEGER", null)
        assertEquals(0, list.size)
        assertTrue(list.isEmpty())
        assertEquals(emptyList(), list)
        assertFailsWith<IndexOutOfBoundsException> { list[0] }
    }
}
