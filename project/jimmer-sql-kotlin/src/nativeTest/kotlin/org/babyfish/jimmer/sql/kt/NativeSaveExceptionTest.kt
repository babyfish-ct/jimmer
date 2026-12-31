package org.babyfish.jimmer.sql.kt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.exception.SaveErrorCode
import org.babyfish.jimmer.sql.exception.SaveException
import org.babyfish.jimmer.sql.runtime.MutationPath

private class SaveExceptionModel(val code: String)

class NativeSaveExceptionTest {
    @Test
    fun testNotUniqueAndSimpleSubtypes() {
        val type = ImmutableType.newBuilder("1", SaveExceptionModel::class)
            .id(0, "id", Int::class)
            .add(1, "code", ImmutablePropCategory.SCALAR, String::class, false)
            .build()
        val prop = type.props.getValue("code")
        val path = MutationPath.root(type)
        val error = SaveException.NotUnique(path, null, setOf(prop), "A")
        assertEquals(SaveErrorCode.NOT_UNIQUE, error.saveErrorCode)
        assertEquals("A", error.getValue(prop))
        assertEquals("A", error[SaveExceptionModel::code])
        assertTrue(error.isMatched(SaveExceptionModel::code))
        assertEquals(mapOf("code" to "A"), error.valueMap)
        assertEquals(listOf(prop), error.props)
        assertTrue(error.message!!.contains("Save error caused by the path"))

        val nullTarget = SaveException.NullTarget(path, "null")
        assertEquals(SaveErrorCode.NULL_TARGET, nullTarget.saveErrorCode)
        val inconsistent = SaveException.InconsistentMappedId(path, "bad", prop)
        assertEquals(SaveErrorCode.INCONSISTENT_MAPPED_ID, inconsistent.saveErrorCode)
        assertEquals(prop, inconsistent.prop)
    }
}
