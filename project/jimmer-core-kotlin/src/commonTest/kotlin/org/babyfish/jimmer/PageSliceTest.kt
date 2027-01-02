package org.babyfish.jimmer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PageSliceTest {

    @Test
    fun testPage() {
        val page = Page(listOf("a", "b"), 10L, 5L)
        assertEquals(listOf("a", "b"), page.rows)
        assertEquals(10L, page.totalRowCount)
        assertEquals(5L, page.totalPageCount)
        assertEquals(page, Page(listOf("a", "b"), 10L, 5L))
        assertEquals(page.hashCode(), Page(listOf("a", "b"), 10L, 5L).hashCode())
        assertNotEquals(page, Page(listOf("a"), 10L, 5L))
        assertEquals("Page{rows=[a, b], totalRowCount=10, totalPageCount=5}", page.toString())
    }

    @Test
    fun testEmptyPage() {
        val page = Page<String>(null, 0L, 0L)
        assertTrue(page.rows.isEmpty())
        assertTrue(Page<String>(emptyList(), 0L, 0L).rows.isEmpty())
        assertEquals(Page<String>(null, 0L, 0L), Page<String>(emptyList(), 0L, 0L))
    }

    @Test
    fun testSlice() {
        val slice = Slice(listOf(1, 2, 3), true, false)
        assertEquals(listOf(1, 2, 3), slice.rows)
        assertTrue(slice.isHead)
        assertFalse(slice.isTail)
        assertEquals(slice, Slice(listOf(1, 2, 3), true, false))
        assertEquals(slice.hashCode(), Slice(listOf(1, 2, 3), true, false).hashCode())
        assertNotEquals(slice, Slice(listOf(1, 2, 3), false, false))
        assertEquals("Slice{rows=[1, 2, 3], isHead=true, isTail=false}", slice.toString())
    }
}
