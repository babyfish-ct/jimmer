package org.babyfish.jimmer.sql.ast.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import org.babyfish.jimmer.sql.ast.LikeMode

class CommonAstUtilityTest {

    @Test
    fun testLikePatternModes() {
        assertEquals("%abc%", LikePattern.of("abc", LikeMode.ANYWHERE))
        assertEquals("abc%", LikePattern.of("abc", LikeMode.START))
        assertEquals("%abc", LikePattern.of("abc", LikeMode.END))
        assertEquals("abc", LikePattern.of("abc", LikeMode.EXACT))
        assertEquals("%abc%", LikePattern.of("%abc", LikeMode.ANYWHERE))
        assertEquals("abc%%", LikePattern.of("abc%", LikeMode.START))
    }

    @Test
    fun testParameterValidation() {
        val value = Any()
        assertSame(value, ParameterUtils.validate("eq", "value", value))
        val error = assertFailsWith<NullPointerException> {
            ParameterUtils.validate<Any>("eq", "value", null)
        }
        assertEquals(
            true,
            error.message!!.contains("eqIf")
        )
    }
}
