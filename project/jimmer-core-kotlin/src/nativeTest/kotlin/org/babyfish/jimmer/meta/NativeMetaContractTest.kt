package org.babyfish.jimmer.meta

import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE
import org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST
import org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR
import org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR_LIST
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class NativeTarget
private class NativeEntity

private class NativeFakeSpi(
    private val type: ImmutableType,
    private val loaded: Set<String>
) : ImmutableSpi {
    override fun __isLoaded(prop: PropId): Boolean =
        type.props.values.firstOrNull { it.id == prop }?.let { it.name in loaded } ?: false
    override fun __isLoaded(prop: String): Boolean = prop in loaded
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? = null
    override fun __get(prop: String): Any? = null
    override fun __hashCode(shallow: Boolean): Int = 0
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
}

class NativeMetaContractTest {

    private fun buildTypes(): Pair<ImmutableType, ImmutableType> {
        val targetType = ImmutableType.newBuilder("1", NativeTarget::class)
            .id(0, "id", Long::class)
            .build()
        val entityType = ImmutableType.newBuilder("1", NativeEntity::class)
            .id(0, "id", Long::class)
            .add(1, "name", SCALAR, String::class, false)
            .add(2, "nullableName", SCALAR, String::class, true)
            .add(3, "tags", SCALAR_LIST, String::class, false)
            .add(4, "target", REFERENCE, NativeTarget::class, true)
            .add(5, "targets", REFERENCE_LIST, NativeTarget::class, false)
            .build()
        return entityType to targetType
    }

    @Test
    fun testKeyMatcher() {
        val (type, _) = buildTypes()
        val name = type.getProp("name")
        val target = type.getProp("target")
        val matcher = KeyMatcher.of(type, mapOf("id" to setOf(type.idProp), "nameAndTarget" to setOf(name, target)))
        assertEquals(setOf(type.idProp, name, target), matcher.allProps.toSet())
        assertEquals(setOf("id", "nameAndTarget"), matcher.toMap().keys)
        assertEquals("id", matcher.match(listOf(type.idProp))!!.name)
        assertEquals("nameAndTarget", matcher.match(listOf(name, target))!!.name)
        assertEquals(listOf(target), matcher.missedProps(listOf(name)))
        assertEquals(emptyList(), matcher.missedProps(listOf(name, target)))
        assertTrue(matcher.match(listOf(name)) == null)
        assertEquals("id", matcher.match(NativeFakeSpi(type, setOf("id")))!!.name)
        assertEquals("nameAndTarget", matcher.match(NativeFakeSpi(type, setOf("name", "target")))!!.name)
        assertTrue(matcher.match(NativeFakeSpi(type, setOf("name"))) == null)
    }

    @Test
    fun testTypedPropFactories() {
        val (type, targetType) = buildTypes()
        val name = type.getProp("name")
        val nullableName = type.getProp("nullableName")
        val tags = type.getProp("tags")
        val target = type.getProp("target")
        val targets = type.getProp("targets")

        assertSame(targetType, target.targetType)
        assertSame(targetType, targets.targetType)
        assertSame(type, name.targetType)

        val scalar = TypedProp.scalar<String, String>(name)
        assertEquals(name, scalar.unwrap())
        assertFalse(scalar.isDesc)
        assertTrue(scalar.desc().isDesc)
        assertTrue(scalar.nullsFirst().isNullsFirst)
        assertTrue(scalar.nullsLast().isNullsLast)
        assertNotNull(TypedProp.scalarList<String, String>(tags))
        assertNotNull(TypedProp.reference<String, NativeTarget>(target))
        assertNotNull(TypedProp.referenceList<String, NativeTarget>(targets))
        assertNotNull(TypedProp.nonNullString<String>(name))
        assertNotNull(TypedProp.nullableString<String>(nullableName))
        assertNotNull(TypedProp.nonNullScalar<String, String>(name))
        assertNotNull(TypedProp.nullableScalar<String, String>(nullableName))
        assertNotNull(TypedProp.nonNullScalarList<String, String>(tags))
        assertNotNull(TypedProp.reference<String, NativeTarget>(target))
        assertNotNull(TypedProp.nullableReference<String, NativeTarget>(target))
        assertFailsWith<IllegalArgumentException> { TypedProp.nonNullReference<String, NativeTarget>(target) }
        assertFailsWith<IllegalArgumentException> { TypedProp.nonNullString<String>(nullableName) }
        assertFailsWith<IllegalArgumentException> { TypedProp.nullableString<String>(name) }
    }
}
