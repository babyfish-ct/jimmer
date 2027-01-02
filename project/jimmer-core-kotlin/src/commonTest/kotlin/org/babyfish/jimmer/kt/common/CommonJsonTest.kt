package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.json.JimmerJson
import org.babyfish.jimmer.json.JsonSerializable
import org.babyfish.jimmer.json.toJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommonJsonTest {

    private enum class SampleEnum {
        A,
        B
    }

    @Test
    fun testSerializeScalarsCollectionsAndNestedStructures() {
        assertNull(JimmerJson.parseJson("null"))
        assertEquals(true, JimmerJson.parseJson("true"))
        assertEquals(42L, JimmerJson.parseJson("42"))
        assertEquals(3.5, JimmerJson.parseJson("3.5"))
        assertEquals("hello", JimmerJson.parseJson("\"hello\""))
        assertEquals(listOf(1L, 2L), JimmerJson.parseJson("[1,2]"))
        assertEquals(mapOf("a" to 1L), JimmerJson.parseJson("""{"a":1}"""))

        assertEquals("null", JimmerJson.serializeJson(null))
        assertEquals("true", true.toJson())
        assertEquals("42", 42.toJson())
        assertEquals("1", 1.toByte().toJson())
        assertEquals("2", 2.toShort().toJson())
        assertEquals("4", 4L.toJson())
        assertEquals("5.5", 5.5f.toJson())
        assertEquals("6.25", 6.25.toJson())
        assertEquals("\"hello\"", "hello".toJson())
        assertEquals("\"x\"", 'x'.toJson())
        assertEquals("[1,2]", listOf(1, 2).toJson())
        assertEquals(
            """{"name":"SQL in Action","edition":1,"authorIds":[1,2]}""",
            linkedMapOf(
                "name" to "SQL in Action",
                "edition" to 1,
                "authorIds" to listOf(1, 2)
            ).toJson()
        )
        assertEquals(
            """{"list":[1,{"inner":[true,null]}],"object":"A"}""",
            linkedMapOf(
                "list" to listOf(1, linkedMapOf("inner" to listOf(true, null))),
                "object" to SampleEnum.A
            ).toJson()
        )
        assertEquals("""{"1":"one","true":"yes"}""", mapOf(1 to "one", true to "yes").toJson())
        assertEquals("\"B\"", SampleEnum.B.toJson())
    }

    @Test
    fun testArraysAndEscapes() {
        assertEquals("[1,2]", byteArrayOf(1, 2).toJson())
        assertEquals("[1,2]", shortArrayOf(1, 2).toJson())
        assertEquals("[1,2]", intArrayOf(1, 2).toJson())
        assertEquals("[1,2]", longArrayOf(1, 2).toJson())
        assertEquals("[1.5,2.5]", floatArrayOf(1.5f, 2.5f).toJson())
        assertEquals("[1.5,2.5]", doubleArrayOf(1.5, 2.5).toJson())
        assertEquals("[\"a\",\"b\"]", charArrayOf('a', 'b').toJson())
        assertEquals("[\"a\",\"b\"]", arrayOf("a", "b").toJson())
        assertEquals("[true,false]", booleanArrayOf(true, false).toJson())

        assertEquals(
            "\"quote=\\\" slash=\\\\ newline=\\n tab=\\t control=\\u0001\"",
            "quote=\" slash=\\ newline=\n tab=\t control=\u0001".toJson()
        )
        assertEquals(
            mapOf("key" to "line1\nline2\t\"quoted\"\\"),
            JimmerJson.parseJson("""{"key":"line1\nline2\t\"quoted\"\\"}""")
        )
        assertEquals("☃", JimmerJson.parseJson("\"\\u2603\""))
    }

    @Test
    fun testJsonSerializableAndErrors() {
        val serializable = object : JsonSerializable {
            override fun toJsonValue(): Any? = mapOf("a" to listOf(1, null, true))
        }
        assertEquals("""{"a":[1,null,true]}""", serializable.toJson())
        val self = object : JsonSerializable {
            override fun toJsonValue(): Any = this
        }
        assertFailsWith<IllegalArgumentException> { self.toJson() }
        assertFailsWith<IllegalArgumentException> { Any().toJson() }
        assertFailsWith<IllegalArgumentException> { Float.NaN.toJson() }
        assertFailsWith<IllegalArgumentException> { Double.POSITIVE_INFINITY.toJson() }
        assertFailsWith<IllegalArgumentException> { mapOf(null to 1).toJson() }
        assertFailsWith<IllegalArgumentException> { JimmerJson.parseJson("") }
        assertFailsWith<IllegalArgumentException> { JimmerJson.parseJson("[1,") }
        assertFailsWith<IllegalArgumentException> { JimmerJson.parseJson("\"unterminated") }
        assertFailsWith<IllegalArgumentException> { JimmerJson.parseJson("unknown") }
        assertTrue(JimmerJson.parseJson("{\"x\": [true, false]}").toString().contains("true"))
    }
}
