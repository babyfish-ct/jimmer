@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.compat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class NativePlatformCompatTest {

    @Test
    fun testPlatformClassOperations() {
        val stringClass = platformClassOf(String::class)
        assertEquals("kotlin.String", stringClass.getName())
        assertEquals(stringClass, platformClassOf(String::class))
        assertEquals("String", platformClassSimpleName(stringClass))
        assertTrue(platformClassMatches(stringClass, platformClassOf(String::class)))
        assertTrue(stringClass.isInstance("abc"))
        assertEquals(false, stringClass.isInstance(1))
        assertEquals("abc", stringClass.cast("abc"))
        assertFailsWith<ClassCastException> {
            @Suppress("UNCHECKED_CAST")
            (stringClass as PlatformClass<String>).cast(1)
        }
        val other = platformClassOf(Int::class)
        assertEquals(false, platformClassMatches(stringClass, other))
        assertEquals(false, stringClass.isAssignableFrom(other))
    }

    @Test
    fun testPlatformUuidAndDuration() {
        val uuid1 = randomUuid()
        val uuid2 = randomUuid()
        assertNotNull(uuid1)
        assertEquals(36, uuid1.toString().length)
        assertNotEquals(uuid1.toString(), uuid2.toString())
        assertIs<PlatformUuid>(uuid1)

        val zero = zeroDuration()
        val five = durationOfMinutes(5)
        assertEquals(kotlin.time.Duration.ZERO, zero.raw)
        assertEquals(5.minutes, five.raw)
    }

    @Test
    fun testImmutableObjectLogicalDeletedAndMerge() {
        assertEquals(false, immutableObjectIsLogicalDeleted(null))
        assertEquals(false, immutableObjectIsLogicalDeleted("x"))
    }
}
