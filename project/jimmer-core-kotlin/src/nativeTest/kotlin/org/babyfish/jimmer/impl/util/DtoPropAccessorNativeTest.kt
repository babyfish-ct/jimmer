package org.babyfish.jimmer.impl.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DtoPropAccessorNativeTest {

    @Test
    fun testObjectConverters() {
        val listGetter = DtoPropAccessor.objectListGetter<String, Int> { it.length }
        assertEquals(listOf(1, 3), listGetter.apply(listOf("a", "abc")))

        val listSetter = DtoPropAccessor.objectListSetter<String, Int> { it.toString() }
        assertEquals(listOf("1", "3"), listSetter.apply(listOf(1, 3)))

        val referenceGetter = DtoPropAccessor.objectReferenceGetter<String, Int> { it.length }
        assertEquals(4, referenceGetter.apply("abcd"))

        val referenceSetter = DtoPropAccessor.objectReferenceSetter<String, Int> { it.toString() }
        assertEquals("12", referenceSetter.apply(12))
    }

    @Test
    fun testEmptyPropIdsRejected() {
        assertFailsWith<IllegalArgumentException> {
            DtoPropAccessor(true, intArrayOf())
        }
    }
}
