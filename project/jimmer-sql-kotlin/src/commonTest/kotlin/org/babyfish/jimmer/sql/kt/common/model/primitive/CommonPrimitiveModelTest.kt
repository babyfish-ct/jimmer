package org.babyfish.jimmer.sql.kt.common.model.primitive

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun primitive(
    id: Long = 1L,
    nullableValues: Boolean = true
): Primitive = new(Primitive::class).by {
    this.id = id
    this.booleanValue = true
    this.booleanRef = if (nullableValues) false else null
    this.charValue = 'A'
    this.charRef = if (nullableValues) 'B' else null
    this.byteValue = 1
    this.byteRef = if (nullableValues) 2 else null
    this.shortValue = 3
    this.shortRef = if (nullableValues) 4 else null
    this.intValue = 5
    this.intRef = if (nullableValues) 6 else null
    this.longValue = 7L
    this.longRef = if (nullableValues) 8L else null
    this.floatValue = 1.5f
    this.floatRef = if (nullableValues) 2.5f else null
    this.doubleValue = 3.5
    this.doubleRef = if (nullableValues) 4.5 else null
}

class CommonPrimitiveModelTest {

    @Test
    fun testPrimitiveEntityValues() {
        val primitive = primitive()
        assertEquals(1L, primitive.id)
        assertEquals(true, primitive.booleanValue)
        assertEquals(false, primitive.booleanRef)
        assertEquals('A', primitive.charValue)
        assertEquals('B', primitive.charRef)
        assertEquals(1.toByte(), primitive.byteValue)
        assertEquals(2.toByte(), primitive.byteRef)
        assertEquals(3.toShort(), primitive.shortValue)
        assertEquals(4.toShort(), primitive.shortRef)
        assertEquals(5, primitive.intValue)
        assertEquals(6, primitive.intRef)
        assertEquals(7L, primitive.longValue)
        assertEquals(8L, primitive.longRef)
        assertEquals(1.5f, primitive.floatValue)
        assertEquals(2.5f, primitive.floatRef)
        assertEquals(3.5, primitive.doubleValue)
        assertEquals(4.5, primitive.doubleRef)

        val nullable = primitive(nullableValues = false)
        assertNull(nullable.booleanRef)
        assertNull(nullable.charRef)
        assertNull(nullable.byteRef)
        assertNull(nullable.shortRef)
        assertNull(nullable.intRef)
        assertNull(nullable.longRef)
        assertNull(nullable.floatRef)
        assertNull(nullable.doubleRef)
        assertEquals(true, nullable.booleanValue)
    }

    @Test
    fun testPrimitiveMetadata() {
        val type = (primitive() as ImmutableSpi).__type()
        assertEquals(
            setOf(
                "id",
                "booleanValue",
                "booleanRef",
                "charValue",
                "charRef",
                "byteValue",
                "byteRef",
                "shortValue",
                "shortRef",
                "intValue",
                "intRef",
                "longValue",
                "longRef",
                "floatValue",
                "floatRef",
                "doubleValue",
                "doubleRef"
            ),
            type.props.keys
        )
        assertEquals("id", type.idProp.name)
        assertEquals("booleanValue", PrimitiveProps.BOOLEAN_VALUE.unwrap().name)
        assertEquals("charRef", PrimitiveProps.CHAR_REF.unwrap().name)
        assertEquals("byteValue", PrimitiveProps.BYTE_VALUE.unwrap().name)
        assertEquals("shortRef", PrimitiveProps.SHORT_REF.unwrap().name)
        assertEquals("intValue", PrimitiveProps.INT_VALUE.unwrap().name)
        assertEquals("longRef", PrimitiveProps.LONG_REF.unwrap().name)
        assertEquals("floatValue", PrimitiveProps.FLOAT_VALUE.unwrap().name)
        assertEquals("doubleRef", PrimitiveProps.DOUBLE_REF.unwrap().name)
    }
}
