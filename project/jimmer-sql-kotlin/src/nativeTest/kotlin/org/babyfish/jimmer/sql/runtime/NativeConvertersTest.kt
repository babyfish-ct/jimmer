@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.compat.randomUuid
import org.babyfish.jimmer.sql.compat.platformClassOf

class NativeConvertersTest {

    @Test
    fun testUuidAndDateConversions() {
        val uuid = randomUuid()
        assertEquals(uuid.toString(), Converters.tryConvert(uuid, platformClassOf(String::class)))
        assertNull(Converters.tryConvert(uuid, platformClassOf(Int::class)))
        val date = PlatformDate(123456L)
        assertEquals(123456L, Converters.tryConvert(date, platformClassOf(Long::class)))
        assertEquals(date.toString(), Converters.tryConvert(date, platformClassOf(String::class)))
        assertEquals(date, Converters.tryConvert(123456L, platformClassOf(PlatformDate::class)))
        assertEquals(123456L, (Converters.tryConvert(123456L, platformClassOf(PlatformDate::class)) as PlatformDate).getTime())
        assertNull(Converters.tryConvert(date, platformClassOf(Int::class)))
    }

    @Test
    fun testNumericAndStringConversions() {
        assertEquals(true, Converters.tryConvert(1, platformClassOf(Boolean::class)))
        assertEquals(12, Converters.tryConvert(12L, platformClassOf(Int::class)))
        assertEquals('a', Converters.tryConvert("abc", platformClassOf(Char::class)))
        assertEquals("abc", Converters.tryConvert("abc", platformClassOf(String::class)))
        assertNull(Converters.tryConvert("abc", platformClassOf(Int::class)))
        val builder = StringBuilder("x")
        assertEquals(builder, Converters.tryConvert(builder, platformClassOf(StringBuilder::class)))
        assertNull(Converters.tryConvert("abc", platformClassOf(StringBuilder::class)))
    }
}
