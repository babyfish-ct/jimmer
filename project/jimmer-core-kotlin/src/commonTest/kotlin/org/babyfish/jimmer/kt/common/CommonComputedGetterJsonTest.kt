package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.kt.common.model.CommonAuthor
import kotlin.test.Test
import kotlin.test.assertEquals

class CommonComputedGetterJsonTest {

    @Test
    fun testPartialSerialization() {
        val partial = CommonAuthor { firstName = "Jim" }
        assertEquals("""{"firstName":"Jim"}""", partial.toString())
    }

    @Test
    fun testCompleteSerializationAndComputedGetter() {
        val complete = CommonAuthor {
            firstName = "Jim"
            lastName = "Miller"
        }
        assertEquals("""{"firstName":"Jim","lastName":"Miller"}""", complete.toString())
        assertEquals("Jim Miller", complete.fullName)
    }
}
