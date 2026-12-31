package org.babyfish.jimmer.kt

import org.babyfish.jimmer.json.JsonSerializable
import org.babyfish.jimmer.json.JimmerJson
import org.babyfish.jimmer.json.toJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ComputedGetterJsonTest {

    @Test
    fun testSerializeScalarsAndCollections() {
        assertEquals("null", JimmerJson.serializeJson(null))
        assertEquals("true", true.toJson())
        assertEquals("42", 42.toJson())
        assertEquals("\"hello\"", "hello".toJson())
        assertEquals("[1,2,3]", listOf(1, 2, 3).toJson())
        assertEquals(
            """{"name":"SQL in Action","edition":1,"authorIds":[1,2]}""",
            linkedMapOf(
                "name" to "SQL in Action",
                "edition" to 1,
                "authorIds" to listOf(1, 2)
            ).toJson()
        )
    }

    @Test
    fun testAllScalarTypes() {
        assertEquals("1", 1.toByte().toJson())
        assertEquals("2", 2.toShort().toJson())
        assertEquals("3", 3.toJson())
        assertEquals("4", 4L.toJson())
        assertEquals("5.5", 5.5f.toJson())
        assertEquals("6.25", 6.25.toJson())
        assertEquals("\"x\"", 'x'.toJson())
    }

    @Test
    fun testAllArrayTypes() {
        assertEquals("[1,2]", byteArrayOf(1, 2).toJson())
        assertEquals("[1,2]", shortArrayOf(1, 2).toJson())
        assertEquals("[1,2]", intArrayOf(1, 2).toJson())
        assertEquals("[1,2]", longArrayOf(1, 2).toJson())
        assertEquals("[1.5,2.5]", floatArrayOf(1.5f, 2.5f).toJson())
        assertEquals("[1.5,2.5]", doubleArrayOf(1.5, 2.5).toJson())
        assertEquals("[\"a\",\"b\"]", charArrayOf('a', 'b').toJson())
        assertEquals("[\"a\",\"b\"]", arrayOf("a", "b").toJson())
        assertEquals("[true,false]", booleanArrayOf(true, false).toJson())
    }

    @Test
    fun testNestedStructuresAndMapKeys() {
        val value = linkedMapOf(
            "list" to listOf(1, linkedMapOf("inner" to listOf(true, null))),
            "object" to SampleEnum.A
        )
        assertEquals(
            """{"list":[1,{"inner":[true,null]}],"object":"A"}""",
            value.toJson()
        )
        assertEquals("""{"1":"one","true":"yes"}""", mapOf(1 to "one", true to "yes").toJson())
    }

    @Test
    fun testEnumsAndStrings() {
        assertEquals("\"B\"", SampleEnum.B.toJson())
        assertEquals(
            "\"quote=\\\" slash=\\\\ newline=\\n tab=\\t control=\\u0001\"",
            "quote=\" slash=\\ newline=\n tab=\t control=\u0001".toJson()
        )
    }

    @Test
    fun testCycleAndInvalidValues() {
        val self = object : JsonSerializable {
            override fun toJsonValue(): Any = this
        }
        assertFailsWith<IllegalArgumentException> { self.toJson() }
        assertFailsWith<IllegalArgumentException> { Any().toJson() }
        assertFailsWith<IllegalArgumentException> { Float.NaN.toJson() }
        assertFailsWith<IllegalArgumentException> { Double.POSITIVE_INFINITY.toJson() }
        assertFailsWith<IllegalArgumentException> { mapOf(null to 1).toJson() }
    }

    private enum class SampleEnum {
        A,
        B
    }
}
