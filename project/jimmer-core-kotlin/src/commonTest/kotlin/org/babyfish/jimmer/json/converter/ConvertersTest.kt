package org.babyfish.jimmer.json.converter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ConvertersTest {

    @Test
    fun testLongToStringConverter() {
        val converter = LongToStringConverter()
        assertEquals("123", converter.output(123L))
        assertEquals(123L, converter.input("123"))
        assertEquals("42", converter.output(42L))
    }

    @Test
    fun testLongListToStringListConverter() {
        val converter = LongListToStringListConverter()
        assertEquals(listOf("1", "2", "3"), converter.output(listOf(1L, 2L, 3L)))
        assertEquals(listOf(1L, 2L, 3L), converter.input(listOf("1", "2", "3")))
    }

    @Test
    fun testDefaultInputIsUnsupported() {
        val converter = Converter<Int, String> { it.toString() }
        assertEquals("7", converter.output(7))
        assertFailsWith<UnsupportedOperationException> {
            converter.input("7")
        }
    }
}
