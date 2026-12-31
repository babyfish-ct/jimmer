package org.babyfish.jimmer.sql.collection

import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi

private class ViewType(override val kotlinClass: KClass<*>) : ImmutableType {
    private val propMap = linkedMapOf<String, ImmutableProp>()
    private var id: ImmutableProp? = null
    override val version: String = "1"
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = propMap
    override val idProp: ImmutableProp get() = id ?: error("no id")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = propMap
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity: Boolean = true
    override val isInstantiable: Boolean = true
    override val isMappedSuperclass: Boolean = false
    override val isEmbeddable: Boolean = false
    override val immutableAnnotation: Annotation? = null

    fun add(prop: ImmutableProp, isId: Boolean = false) {
        propMap[prop.name] = prop
        if (isId) id = prop
    }
}

private class ViewProp(
    override val declaringType: ImmutableType,
    override val name: String,
    override val id: PropId,
    override val category: ImmutablePropCategory = ImmutablePropCategory.SCALAR
) : ImmutableProp {
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition: Boolean = false
    override val targetType: ImmutableType get() = declaringType
}

private class ViewEntity(
    private val type: ImmutableType,
    private val values: Map<PropId, Any?>
) : ImmutableSpi {
    override fun __isLoaded(prop: PropId): Boolean = values.containsKey(prop)
    override fun __isLoaded(prop: String): Boolean = type.props[prop]?.let { values.containsKey(it.id) } ?: false
    override fun __isVisible(prop: PropId): Boolean = true
    override fun __isVisible(prop: String): Boolean = true
    override fun __get(prop: PropId): Any? = values[prop]
    override fun __get(prop: String): Any? = type.props[prop]?.let { values[it.id] }
    override fun __hashCode(shallow: Boolean): Int = values.hashCode()
    override fun __equals(obj: Any?, shallow: Boolean): Boolean = this === obj
    override fun __type(): ImmutableType = type
}

class CollectionViewContractTest {

    private fun fixture(): Triple<ViewType, ImmutableProp, List<ViewEntity>> {
        val type = ViewType(Any::class)
        val id = ViewProp(type, "id", PropId.byIndex(0))
        type.add(id, isId = true)
        val entities = listOf(1L, 2L, 3L).map { ViewEntity(type, mapOf(id.id to it)) }
        return Triple(type, id, entities)
    }

    @Test
    fun testIdViewListReadOperations() {
        val (type, _, entities) = fixture()
        val list = IdViewList<ViewEntity, Long>(type, entities)
        assertEquals(3, list.size)
        assertFalse(list.isEmpty())
        assertEquals(1L, list[0])
        assertTrue(list.contains(2L))
        assertTrue(list.containsAll(listOf(1L, 3L)))
        assertFalse(list.contains(9L))
        assertEquals(1, list.indexOf(2L))
        assertEquals(2, list.lastIndexOf(3L))
        assertEquals(-1, list.indexOf(9L))
        assertEquals(listOf(1L, 2L, 3L), list.toList())
        assertContentEquals(arrayOf<Any?>(1L, 2L, 3L), list.toArray())
        val dest = arrayOfNulls<Any>(5)
        assertSame(dest, list.toArray(dest))
        assertEquals(listOf<Any?>(1L, 2L, 3L, null, null), dest.toList())
        assertEquals(listOf(1L, 2L, 3L).hashCode(), list.hashCode())
        assertEquals(listOf(1L, 2L, 3L), list)
        assertEquals("[1, 2, 3]", list.toString())
        assertEquals(listOf(2L, 3L), list.subList(1, 3).toList())
        assertEquals(2L, list.listIterator(1).next())
        assertFailsWith<UnsupportedOperationException> { list.add(4L) }
        assertFailsWith<UnsupportedOperationException> { list.remove(1L) }
        assertFailsWith<UnsupportedOperationException> { list[0] = 9L }
        assertFailsWith<UnsupportedOperationException> { list.clear() }
        val iterator = list.iterator()
        iterator.next()
        assertFailsWith<UnsupportedOperationException> { iterator.remove() }
    }

    @Test
    fun testManyToManyViewListReadOperations() {
        val (type, _, _) = fixture()
        val deeper = ViewProp(type, "deeper", PropId.byIndex(1))
        type.add(deeper)
        val middleList = listOf("a", "b", "c").map { value ->
            ViewEntity(type, mapOf(deeper.id to value))
        }
        val list = ManyToManyViewList<ViewEntity, String>(deeper.id, middleList)
        assertEquals(3, list.size)
        assertEquals("b", list[1])
        assertTrue(list.contains("c"))
        assertEquals(2, list.indexOf("c"))
        assertEquals(0, list.lastIndexOf("a"))
        assertEquals(-1, list.indexOf("missing"))
        assertEquals(listOf("a", "b", "c"), list.toList())
        assertEquals("" + listOf("a", "b", "c"), "" + list)
        assertEquals(listOf("a", "b", "c"), list)
        assertContentEquals(arrayOf<Any?>("a", "b", "c"), list.toArray())
        val dest = arrayOfNulls<Any>(5)
        assertSame(dest, list.toArray(dest))
        assertEquals(listOf<Any?>("a", "b", "c", null, null), dest.toList())
        assertEquals(listOf<Any?>("a", "b", "c"), list.toArray(arrayOfNulls<Any>(2)).toList())
        assertEquals(listOf("b", "c"), list.subList(1, 3).toList())
        assertEquals("b", list.listIterator(1).next())
        assertFailsWith<UnsupportedOperationException> { list.add("d") }
        assertFailsWith<UnsupportedOperationException> { list.removeAt(0) }
        assertFailsWith<UnsupportedOperationException> { list[0] = "x" }
        assertFailsWith<UnsupportedOperationException> { list.clear() }
    }
}
