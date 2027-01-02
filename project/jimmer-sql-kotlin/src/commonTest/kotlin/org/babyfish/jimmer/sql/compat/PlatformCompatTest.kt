package org.babyfish.jimmer.sql.compat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlatformCompatTest {

    @Test
    fun testPlatformObjects() {
        assertEquals("x", PlatformObjects.requireNonNull("x", "required"))
        assertFailsWith<NullPointerException> {
            PlatformObjects.requireNonNull<Any>(null, "required")
        }
        assertTrue(PlatformObjects.equals("a", "a"))
        assertEquals(false, PlatformObjects.equals("a", "b"))
        assertEquals(true, PlatformObjects.equals(null, null))
        assertEquals(0, PlatformObjects.hashCode(null))
        assertEquals("a".hashCode(), PlatformObjects.hashCode("a"))
        assertEquals(31 * (31 + "a".hashCode()) + 2, PlatformObjects.hash("a", 2))
    }

    @Test
    fun testCopyOnWriteListFactory() {
        val list = jCopyOnWriteList<String>()
        assertTrue(list.isEmpty())
        list.add("a")
        list.add("b")
        assertEquals(listOf("a", "b"), list.toList())
        assertEquals("a", list.set(0, "c"))
        assertEquals(listOf("c", "b"), list.toList())
        assertTrue(list.remove("b"))
        assertEquals(listOf("c"), list.toList())
    }
    @Test
    fun testPlatformClassToken() {
        val stringClass = platformClassOf(String::class)
        assertEquals(stringClass, platformClassOf(String::class))
        assertTrue(stringClass.isInstance("x"))
        assertEquals("x", stringClass.cast("x"))
        @Suppress("UNCHECKED_CAST")
        val typed = stringClass as PlatformClass<String>
        assertFailsWith<ClassCastException> { typed.cast(1) }
        assertEquals("String", platformClassSimpleName(stringClass))
    }

    @Test
    fun testPlatformThreadLocal() {
        val local = PlatformThreadLocal<String?>()
        assertEquals(null, local.get())
        local.set("value")
        assertEquals("value", local.get())
        local.set(null)
        assertEquals(null, local.get())
        local.set("again")
        local.remove()
        assertEquals(null, local.get())
    }

    @Test
    fun testPlatformDate() {
        val earlier = PlatformDate(1000L)
        val later = PlatformDate(2000L)
        assertEquals(1000L, earlier.getTime())
        assertEquals(2000L, later.getTime())
        assertEquals(true, earlier.compareTo(later) < 0)
        assertEquals(true, later.compareTo(earlier) > 0)
        assertEquals(0, earlier.compareTo(PlatformDate(1000L)))
    }
}
