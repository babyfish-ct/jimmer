package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.kt.fromString
import org.babyfish.jimmer.kt.common.model.CommonLongData
import kotlin.test.Test
import kotlin.test.assertEquals

class CommonLongDataTest {

    @Test
    fun testJsonConverterSerializationRoundTrip() {
        val data = CommonLongData {
            nonNullValue = 1L
            nullableValue = 2L
            values = listOf(1L, 2L)
        }
        val json = data.toString()
        assertEquals(
            """{"nonNullValue":"1","nullableValue":"2","values":["1","2"]}""",
            json
        )
        val data2 = fromString<CommonLongData>(json)
        assertEquals(data, data2)
    }
}
