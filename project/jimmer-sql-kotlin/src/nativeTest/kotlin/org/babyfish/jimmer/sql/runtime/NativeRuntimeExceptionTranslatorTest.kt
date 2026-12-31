package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NativeRuntimeExceptionTranslatorTest {

    @Test
    fun testComposedRuntimeExceptionTranslator() {
        assertNull(RuntimeExceptionTranslator.of(null))
        assertNull(RuntimeExceptionTranslator.of(emptyList()))

        val original = IllegalStateException("original")
        val first = ExceptionTranslator<Exception> { exception, _ ->
            if (exception is IllegalStateException) IllegalArgumentException("first") else null
        }
        val second = ExceptionTranslator<Exception> { exception, _ ->
            if (exception is IllegalArgumentException) UnsupportedOperationException("second") else null
        }
        val combined = RuntimeExceptionTranslator.of(listOf(first, second))!!
        val translated = combined.translate(original, null)
        assertEquals("second", translated!!.message)
        assertEquals("second", combined.translate(original, null)!!.message)
    }
}
