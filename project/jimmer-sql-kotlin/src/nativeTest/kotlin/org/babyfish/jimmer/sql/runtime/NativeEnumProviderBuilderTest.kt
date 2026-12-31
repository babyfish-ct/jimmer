package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.babyfish.jimmer.sql.compat.platformClassOf

private enum class Color {
    RED,
    GREEN
}

class NativeEnumProviderBuilderTest {
    @Test
    fun testMappingAndDefaultValue() {
        val builder = EnumProviderBuilder.of(
            Color::class,
            platformClassOf(String::class)
        ) { it.name.lowercase() }
        builder.map(Color.RED, "r")
        val provider = builder.build()
        assertEquals(Color.RED, provider.toScalar("r"))
        assertEquals("green", provider.toSql(Color.GREEN))
        assertEquals(platformClassOf(Color::class), provider.scalarType)
        assertEquals(platformClassOf(String::class), provider.sqlType)
    }

    @Test
    fun testConflictAndDuplicateMapping() {
        val builder = EnumProviderBuilder.of(
            Color::class,
            String::class
        ) { it.name.lowercase() }
        builder.map(Color.RED, "r")
        builder.map(Color.GREEN, "r")
        assertFailsWith<IllegalStateException> {
            builder.build()
        }
        assertFailsWith<IllegalStateException> {
            builder.map(Color.GREEN, "g")
        }
        assertFailsWith<IllegalArgumentException> {
            EnumProviderBuilder.of(
                Color::class,
                String::class
            ) { it.name.lowercase() }.build().toScalar("missing")
        }
    }
}
