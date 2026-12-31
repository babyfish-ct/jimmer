package org.babyfish.jimmer.impl.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PropNameNativeTest {
    @Test
    fun testFromBeanGetterName() {
        val getter = PropName.fromBeanGetterName("getFirstName", false)
        assertEquals("firstName", getter.text)
        assertFalse(getter.isRecordStyle)

        val boolGetter = PropName.fromBeanGetterName("isActive", true)
        assertEquals("active", boolGetter.text)
        assertFalse(boolGetter.isRecordStyle)

        val record = PropName.fromBeanGetterName("firstName", false)
        assertEquals("firstName", record.text)
        assertTrue(record.isRecordStyle)

        val plainIs = PropName.fromBeanGetterName("is", true)
        assertEquals("is", plainIs.text)
        assertTrue(plainIs.isRecordStyle)
    }
}
