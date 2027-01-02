package org.babyfish.jimmer.kt

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.Input
import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.UnloadedException
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.runtime.ListDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private interface FakeChild
private interface FakeEntity

private class FakeImmutable(
    private val type: ImmutableType,
    private val values: Map<PropId, Any?>
) : ImmutableSpi, FakeChild, FakeEntity {
    private fun propId(name: String): PropId = type.props[name]?.id ?: PropId.byName(name)
    override fun __isLoaded(prop: PropId): Boolean = values.containsKey(prop)
    override fun __isLoaded(prop: String): Boolean = values.containsKey(propId(prop))
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? {
        if (!values.containsKey(prop)) throw UnloadedException(platformClassOf(type.kotlinClass), type.props.values.firstOrNull { it.id == prop }?.name ?: prop.toString())
        return values[prop]
    }
    override fun __get(prop: String): Any? {
        val id = propId(prop)
        if (!values.containsKey(id)) throw UnloadedException(platformClassOf(type.kotlinClass), prop)
        return values[id]
    }
    override fun __hashCode(shallow: Boolean): Int = values.hashCode()
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
}

private class FakeDraft(
    private val ctx: DraftContext?,
    private val type: ImmutableType,
    base: Any?
) : DraftSpi {
    private val values = linkedMapOf<PropId, Any?>()
    private var resolved: ImmutableSpi? = null

    init {
        if (base is ImmutableSpi) {
            for (prop in type.props.values) {
                if (base.__isLoaded(prop.id)) values[prop.id] = base.__get(prop.id)
            }
        }
    }

    private fun propId(name: String): PropId = type.props[name]?.id ?: error("No prop $name")
    private fun checkMutable() { if (resolved != null) throw IllegalStateException("Resolved") }
    override fun __unload(prop: PropId) { checkMutable(); values.remove(prop) }
    override fun __unload(prop: String) { __unload(propId(prop)) }
    override fun __set(prop: PropId, value: Any?) { checkMutable(); values[prop] = value }
    override fun __set(prop: String, value: Any?) { __set(propId(prop), value) }
    override fun __show(prop: PropId, show: Boolean) {}
    override fun __show(prop: String, show: Boolean) {}
    override fun __draftContext(): DraftContext? = ctx
    override fun __getListDraft(prop: PropId): ListDraft<*>? = null
    override fun __setListDraft(prop: PropId, draft: ListDraft<*>?) {}
    override fun __isLoaded(prop: PropId): Boolean = values.containsKey(prop)
    override fun __isLoaded(prop: String): Boolean = values.containsKey(propId(prop))
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? {
        if (!values.containsKey(prop)) throw UnloadedException(platformClassOf(type.kotlinClass), type.props.values.firstOrNull { it.id == prop }?.name ?: prop.toString())
        return values[prop]
    }
    override fun __get(prop: String): Any? {
        val id = propId(prop)
        if (!values.containsKey(id)) throw UnloadedException(platformClassOf(type.kotlinClass), prop)
        return values[id]
    }
    override fun __hashCode(shallow: Boolean): Int = values.hashCode()
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
    override fun __resolve(): Any {
        val result = FakeImmutable(type, values.toMap())
        resolved = result
        return result
    }
    override fun __isResolved(): Boolean = resolved != null
}

private object FakeModel {
    private var childTypeRef: ImmutableType? = null
    val childType: ImmutableType = ImmutableType.newBuilder(
        "1", FakeChild::class, emptyList()
    ) { ctx, base -> FakeDraft(ctx, childTypeRef!!, base) }
        .id(0, "id", Long::class)
        .add(1, "label", ImmutablePropCategory.SCALAR, String::class, true)
        .build()
        .also { childTypeRef = it }

    private var entityTypeRef: ImmutableType? = null
    val entityType: ImmutableType = ImmutableType.newBuilder(
        "1", FakeEntity::class, emptyList()
    ) { ctx, base -> FakeDraft(ctx, entityTypeRef!!, base) }
        .id(0, "id", Long::class)
        .add(1, "name", ImmutablePropCategory.SCALAR, String::class, true)
        .add(2, "child", ImmutablePropCategory.REFERENCE, FakeChild::class, true)
        .add(3, "children", ImmutablePropCategory.REFERENCE_LIST, FakeChild::class, false)
        .build()
        .also { entityTypeRef = it }
}

private class FakeChildValue(val id: Long, val label: String?)

private fun childImmutable(value: FakeChildValue): Int? = null

private fun child(q: FakeChildValue): FakeImmutable {
    val draft = FakeDraft(null, FakeModel.childType, null)
    draft.__set("id", q.id)
    draft.__set("label", q.label)
    return draft.__resolve() as FakeImmutable
}

private fun entity(
    id: Long = 1L,
    name: String? = "root",
    childValue: FakeChildValue? = null,
    children: List<FakeChildValue> = emptyList(),
    loaded: Set<String> = setOf("id", "name", "child", "children")
): FakeImmutable {
    val draft = FakeDraft(null, FakeModel.entityType, null)
    for (name0 in loaded) {
        when (name0) {
            "id" -> draft.__set("id", id)
            "name" -> draft.__set("name", name)
            "child" -> draft.__set("child", childValue?.let { child(it) })
            "children" -> draft.__set("children", children.map { child(it) })
        }
    }
    return draft.__resolve() as FakeImmutable
}

class NativeImmutableObjectsContractTest {

    @Test
    fun testLoadedGetAndChains() {
        val value = entity(childValue = FakeChildValue(10L, "child"), loaded = setOf("id", "name", "child"))
        val type = FakeModel.entityType
        val idProp = type.getProp("id")
        val nameProp = type.getProp("name")
        val childProp = type.getProp("child")
        val childrenProp = type.getProp("children")

        assertTrue(ImmutableObjects.isLoaded(value, idProp))
        assertTrue(ImmutableObjects.isLoaded(value, "name"))
        assertTrue(ImmutableObjects.isLoaded(value, TypedProp.scalar<String?, String?>(nameProp)))
        assertTrue(ImmutableObjects.isLoaded(value, nameProp))
        assertFalse(ImmutableObjects.isLoaded(value, "missing"))
        assertEquals(1L, ImmutableObjects.get(value, idProp.id))
        assertEquals("root", ImmutableObjects.get(value, "name"))
        assertEquals("root", ImmutableObjects.get(value, nameProp))
        assertEquals("root", ImmutableObjects.get(value, TypedProp.scalar<FakeImmutable, String?>(nameProp)))
        assertFailsWith<UnloadedException> { ImmutableObjects.get(value, childrenProp) }
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.get("not immutable", nameProp) }
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.isLoaded("not immutable", "name") }

        assertTrue(ImmutableObjects.isLoadedChain(value, idProp.id))
        assertTrue(ImmutableObjects.isLoadedChain(value, childProp.id, FakeModel.childType.getProp("label").id))
        assertFalse(ImmutableObjects.isLoadedChain(value, childrenProp.id, FakeModel.childType.getProp("label").id))
        assertFailsWith<IllegalArgumentException> {
            ImmutableObjects.isLoadedChain(value, nameProp.id, idProp.id)
        }
        assertNull(ImmutableObjects.getDiscriminator(value))
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.getDiscriminator("x") }
    }

    @Test
    fun testIdOnlyAndLonely() {
        val fullChild = FakeChildValue(10L, "child")
        val value = entity(childValue = fullChild, children = listOf(fullChild))
        val type = FakeModel.entityType
        val childType = FakeModel.childType
        assertFalse(ImmutableObjects.isIdOnly(value))
        assertFalse(ImmutableObjects.isIdOnly(null))
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.isIdOnly("x") }

        val idOnly = ImmutableObjects.makeIdOnly<FakeImmutable>(type, 2L)!!
        assertTrue(ImmutableObjects.isIdOnly(idOnly))
        assertEquals(2L, ImmutableObjects.get(idOnly, "id"))
        assertFalse(ImmutableObjects.isLoaded(idOnly, "name"))
        assertNull(ImmutableObjects.makeIdOnly<FakeImmutable>(type, null))
        val idOnlyChild = ImmutableObjects.makeIdOnly<FakeImmutable>(childType, 11L)!!
        assertTrue(ImmutableObjects.isIdOnly(idOnlyChild))
        assertEquals(11L, ImmutableObjects.get(idOnlyChild, "id"))

        assertFalse(ImmutableObjects.isLonely(value))
        assertTrue(ImmutableObjects.isLonely(idOnly))
        assertTrue(ImmutableObjects.isLonely(child(fullChild)))
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.isLonely("x") }

        val lonely = ImmutableObjects.toLonely(value)
        assertTrue(ImmutableObjects.isLonely(lonely))
        assertEquals("root", ImmutableObjects.get(lonely, "name"))
        assertEquals(10L, ImmutableObjects.get(ImmutableObjects.get(lonely, "child") as ImmutableSpi, "id"))
        assertFalse(ImmutableObjects.isLoaded(lonely, "children"))

        assertEquals(ImmutableObjects.get(idOnly, "id"), ImmutableObjects.get(ImmutableObjects.toIdOnly(idOnly), "id"))
        assertEquals(listOf(11L), ImmutableObjects.toIdOnly(listOf(idOnlyChild)).map { ImmutableObjects.get(it, "id") })
        assertEquals(setOf(11L), ImmutableObjects.toIdOnly(setOf(idOnlyChild)).map { ImmutableObjects.get(it, "id") }.toSet())
        assertEquals(listOf(11L), ImmutableObjects.toIdOnly(sequenceOf(idOnlyChild).asIterable()).map { ImmutableObjects.get(it, "id") })
        assertNull(ImmutableObjects.toIdOnly<FakeImmutable?>(null))
        assertFailsWith<ClassCastException> { ImmutableObjects.toIdOnly("x") }
    }

    @Test
    fun testMergeDeepCloneEmptyStringToNullAndJson() {
        val a = entity(name = "a", loaded = setOf("id", "name"))
        val b = entity(name = "b", childValue = FakeChildValue(3L, ""), loaded = setOf("id", "name", "child", "children"))
        assertSame(a, ImmutableObjects.merge(a))
        val merged = ImmutableObjects.merge(a, b)
        assertEquals("b", ImmutableObjects.get(merged, "name"))
        assertEquals(3L, ImmutableObjects.get(ImmutableObjects.get(merged, "child") as ImmutableSpi, "id"))
        assertSame(a, ImmutableObjects.merge<FakeImmutable?>(null, a, null))
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.merge("x") }
        assertFailsWith<IllegalArgumentException> { ImmutableObjects.merge(a, child(FakeChildValue(1L, "x"))) }

        val clone = ImmutableObjects.deepClone(merged)
        assertNotSame(merged, clone)
        assertEquals("b", ImmutableObjects.get(clone, "name"))
        assertNull(ImmutableObjects.deepClone<FakeImmutable?>(null))

        val blank = entity(name = "", childValue = FakeChildValue(4L, ""), loaded = setOf("id", "name", "child"))
        val normalized = ImmutableObjects.emptyStringToNull(blank)
        assertNull(ImmutableObjects.get(normalized, "name"))
        val normalizedChild = ImmutableObjects.get(normalized, "child") as ImmutableSpi
        assertNull(ImmutableObjects.get(normalizedChild, "label"))
        assertNull(ImmutableObjects.emptyStringToNull(setOf(blank)).single().let { ImmutableObjects.get(it, "name") })
        assertNull(ImmutableObjects.emptyStringToNull(listOf(blank)).single().let { ImmutableObjects.get(it, "name") })
        assertSame("x", ImmutableObjects.emptyStringToNull("x"))

        val json = ImmutableObjects.toString(merged)
        val decoded = ImmutableObjects.fromString(FakeEntity::class, json)
        assertEquals("b", ImmutableObjects.get(decoded, "name"))
        assertFalse(ImmutableObjects.isLogicalDeleted(merged))
    }

    @Test
    fun testKtHelpers() {
        val value = entity(childValue = FakeChildValue(10L, "child"))
        assertFalse(isLonely(value))
        assertNull(getDiscriminator(value))
        assertTrue(isLonely(toLonely(value)))
        assertTrue(deepClone(value) !== value)
        assertTrue(merge(value) === value)
    }
    @Test
    fun testInternalDraftContextAndProduceList() {
        val base = entity()
        val results = Internal.produceList(
            FakeModel.entityType,
            listOf(base),
            null
        )
        assertEquals(1, results.size)
        assertTrue(results[0] is FakeImmutable)
        assertEquals("root", ImmutableObjects.get(results[0], "name"))
        assertEquals(42, Internal.usingSqlDraftContext { ctx ->
            assertTrue(ctx === Internal.currentDraftContext())
            42
        })
        val contextValue = Internal.requiresNewDraftContext { ctx ->
            assertTrue(ctx === Internal.currentDraftContext())
            "ctx"
        }
        assertEquals("ctx", contextValue)
        val original = listOf("a", "b")
        assertSame(original, Internal.prepareListForAssignment<String>(null, original))
        assertNull(Internal.prepareListForAssignment<String>(null, null))
    }

}
