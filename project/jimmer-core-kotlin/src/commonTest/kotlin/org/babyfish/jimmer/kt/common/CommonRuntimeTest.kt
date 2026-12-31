package org.babyfish.jimmer.kt.common

import org.babyfish.jimmer.CircularReferenceException
import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.EmbeddableDto
import org.babyfish.jimmer.Input
import org.babyfish.jimmer.UnloadedException
import org.babyfish.jimmer.View
import org.babyfish.jimmer.compat.platformClassMatches
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.compat.platformClassSimpleName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class RuntimeEntity(val value: String)

private class RuntimeView(private val entity: RuntimeEntity) : View<RuntimeEntity> {
    override fun toEntity(): RuntimeEntity = entity
}

private class RuntimeEmbeddableDto(private val entity: RuntimeEntity) : EmbeddableDto<RuntimeEntity> {
    override fun toImmutable(): RuntimeEntity = entity
}

private class RuntimeInput(private val entity: RuntimeEntity) : Input<RuntimeEntity> {
    override fun toEntity(): RuntimeEntity = entity
}

class CommonRuntimeTest {

    @Test
    fun testPlatformClassOperations() {
        val stringClass = platformClassOf(String::class)
        val sameClass = platformClassOf(String::class)
        assertEquals(stringClass, sameClass)
        assertEquals(stringClass.hashCode(), sameClass.hashCode())
        assertTrue(platformClassMatches(stringClass, sameClass))
        assertEquals("String", platformClassSimpleName(stringClass))
        assertTrue(stringClass.getName().isNotEmpty())
        assertTrue(stringClass.isInstance("abc"))
        assertFalse(stringClass.isInstance(1))
        assertEquals("abc", stringClass.cast("abc"))
        assertFailsWith<ClassCastException> {
            stringClass.cast(1)
        }
        val intClass = platformClassOf(Int::class)
        assertFalse(stringClass == intClass)
        assertFalse(platformClassMatches(stringClass, intClass))
        assertFalse(stringClass.isAssignableFrom(intClass))
    }

    @Test
    fun testDraftConsumerUncheckedException() {
        val runtime = IllegalStateException("runtime")
        val runtimeThrown = assertFailsWith<IllegalStateException> {
            DraftConsumerUncheckedException.rethrow(runtime)
        }
        assertSame(runtime, runtimeThrown)

        val error = AssertionError("error")
        val errorThrown = assertFailsWith<AssertionError> {
            DraftConsumerUncheckedException.rethrow(error)
        }
        assertSame(error, errorThrown)

        val checked = Throwable("checked")
        val wrapped = assertFailsWith<DraftConsumerUncheckedException> {
            DraftConsumerUncheckedException.rethrow(checked)
        }
        assertSame(checked, wrapped.cause)
        assertTrue(wrapped.message!!.contains("Cannot produce immutable"))
        assertTrue(wrapped is RuntimeException)
    }

    @Test
    fun testUnloadedExceptionAndCircularReference() {
        val type = platformClassOf(String::class)
        val exception = UnloadedException(type, "length")
        assertEquals(type, exception.type)
        assertEquals("length", exception.prop)
        assertNotNull(exception.message)
        assertTrue(exception.message!!.contains("length"))
        assertTrue(CircularReferenceException() is RuntimeException)
    }

    @Test
    fun testViewEmbeddableDtoAndInputContracts() {
        val entity = RuntimeEntity("value")
        val view = RuntimeView(entity)
        assertSame(entity, view.toEntity())
        assertSame(entity, view.toImmutable())
        val embeddable = RuntimeEmbeddableDto(entity)
        assertSame(entity, embeddable.toImmutable())
        val input = RuntimeInput(entity)
        assertSame(entity, input.toEntity())
        assertSame(entity, input.toImmutable())

        val type = platformClassOf(RuntimeEntity::class)
        val nonNull = Input.unknownNonNullProperty(type, "value")
        assertTrue(nonNull is IllegalStateException)
        assertTrue(nonNull.message!!.contains("value"))
        val nullable = Input.unknownNullableProperty(type, "value")
        assertTrue(nullable is IllegalStateException)
        assertTrue(nullable.message!!.contains("value"))
    }
}
