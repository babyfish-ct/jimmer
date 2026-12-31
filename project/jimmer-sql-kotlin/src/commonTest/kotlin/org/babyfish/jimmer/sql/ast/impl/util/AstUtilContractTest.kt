package org.babyfish.jimmer.sql.ast.impl.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class Box(val value: Int) {
    override fun equals(other: Any?): Boolean = other is Box && other.value == value
    override fun hashCode(): Int = value
    override fun toString(): String = "Box($value)"
}

class AstUtilContractTest {

    @Test
    fun testIdentityMapUsesIdentityAndTracksIterationOrder() {
        val map = IdentityMap<Any, String>()
        val first = Box(1)
        val second = Box(1)
        assertTrue(map.isEmpty())
        assertNull(map.put(first, "first"))
        assertEquals("first", map.put(first, "first-updated"))
        assertNull(map.get(second))
        assertNull(map.put(second, "second"))
        assertEquals("first-updated", map.get(first))
        assertEquals("second", map.get(second))
        assertEquals(listOf("first-updated", "second"), map.toList())
        assertFalse(map.isEmpty())
        assertEquals("{Box(1): first-updated, Box(1): second}", map.toString())

        map.replaceAll { it.uppercase() }
        assertEquals(listOf("FIRST-UPDATED", "SECOND"), map.toList())

        map.removeAll { _, value -> value == "FIRST-UPDATED" }
        assertEquals(listOf("SECOND"), map.toList())
        assertNull(map.get(first))
        assertTrue(map.get(second) == "SECOND")

        val iterator = map.iterator()
        map.put(Box(3), "third")
        assertFailsWith<ConcurrentModificationException> { iterator.hasNext() }
    }

    @Test
    fun testIdentityPairSetUsesIdentity() {
        val set = IdentityPairSet<Any, Any>()
        val a1 = Box(1)
        val a2 = Box(1)
        val b1 = Box(2)
        assertTrue(set.add(a1, b1))
        assertFalse(set.add(a1, b1))
        assertTrue(set.has(a1, b1))
        assertFalse(set.has(a2, b1))
        assertTrue(set.add(a2, b1))
        assertTrue(set.has(a2, b1))
    }

    @Test
    fun testIteratorsAndInListChunking() {
        val concat = ConcattedIterator.of(
            listOf(1).iterator(),
            emptyList<Int>().iterator(),
            listOf(2, 3).iterator()
        )
        val values = mutableListOf<Int>()
        while (concat.hasNext()) values += concat.next()
        assertEquals(listOf(1, 2, 3), values)
        assertFailsWith<NoSuchElementException> { ConcattedIterator.of<Int>().next() }

        val flattened = FlaternIterator(
            listOf(listOf(1, 2), emptyList(), listOf(3)).iterator()
        )
        val flatValues = mutableListOf<Int>()
        while (flattened.hasNext()) flatValues += flattened.next()
        assertEquals(listOf(1, 2, 3), flatValues)
        assertFailsWith<NoSuchElementException> { FlaternIterator(emptyList<List<Int>>().iterator()).next() }

        val chunks = InList(listOf(1, 2, 3), padding = false, maximum = 2)
        val iterator = chunks.iterator()
        val first = iterator.next().toList()
        val second = iterator.next().toList()
        assertEquals(listOf(1, 2), first)
        assertEquals(listOf(3), second)
        assertFalse(iterator.hasNext())
    }

    @Test
    fun testJdbcOptionValidator() {
        SqlOptionValidator.validateLocalFetchSize(null)
        SqlOptionValidator.validateLocalFetchSize(0)
        SqlOptionValidator.validateDefaultFetchSize(1)
        SqlOptionValidator.validateLocalQueryTimeout(0)
        SqlOptionValidator.validateDefaultQueryTimeout(1)
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateLocalFetchSize(-1) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateDefaultFetchSize(0) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateLocalQueryTimeout(-1) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateDefaultQueryTimeout(0) }
    }
}
