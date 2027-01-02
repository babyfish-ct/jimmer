package org.babyfish.jimmer.sql.kt.cache

import org.babyfish.jimmer.sql.cache.ParameterMaps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParameterMapsTest {

    @Test
    fun testEmpty() {
        val map = ParameterMaps.of<String, Int>()
        assertTrue(map.isEmpty())
        assertEquals(emptyMap(), map.toMap())
    }

    @Test
    fun testSingle() {
        val map = ParameterMaps.of("a", 1)
        assertEquals(1, map["a"])
        assertEquals(mapOf("a" to 1), map.toMap())
        assertTrue(ParameterMaps.of<String, Int?>("a", null).isEmpty())
    }

    @Test
    fun testTwoAndThree() {
        val two = ParameterMaps.of("a", 1, "b", 2)
        assertEquals(mapOf("a" to 1, "b" to 2), two.toMap())
        val twoWithNull = ParameterMaps.of<String, Int?>("a", 1, "b", null)
        assertEquals(mapOf("a" to 1), twoWithNull.toMap())
        assertTrue(ParameterMaps.of<String, Int?>("a", null, "b", null).isEmpty())

        val three = ParameterMaps.of("a", 1, "b", 2, "c", 3)
        assertEquals(mapOf("a" to 1, "b" to 2, "c" to 3), three.toMap())
        val threeWithNull = ParameterMaps.of<String, Int?>("a", null, "b", 2, "c", null)
        assertEquals(mapOf("b" to 2), threeWithNull.toMap())
        assertTrue(ParameterMaps.of<String, Int?>("a", null, "b", null, "c", null).isEmpty())
        assertNull(three["missing"])
    }
}
