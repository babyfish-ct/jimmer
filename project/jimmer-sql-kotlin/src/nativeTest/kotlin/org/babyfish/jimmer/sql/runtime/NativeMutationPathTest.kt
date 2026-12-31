package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.mutation.AffectedRows
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.exception.CircularDeletionException

private class PathType(private val name: String) : ImmutableType {
    override val version = "1"
    override val kotlinClass = PathModel::class
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = emptyMap()
    override val idProp: ImmutableProp get() = error("unused")
    override val versionProp: ImmutableProp? = null
    override val declaredProps: Map<String, ImmutableProp> get() = emptyMap()
    override val allTypes: Set<ImmutableType> get() = setOf(this)
    override val directDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val allDerivedTypes: Set<ImmutableType> get() = emptySet()
    override val isEntity = true
    override val isInstantiable = true
    override val isMappedSuperclass = false
    override val isEmbeddable = false
    override val immutableAnnotation: Annotation? = null
    override fun toString(): String = name
}

private class PathModel

private class PathProp(
    override val declaringType: ImmutableType,
    override val targetType: ImmutableType,
    override val name: String = "child",
    override val category: ImmutablePropCategory = ImmutablePropCategory.REFERENCE,
    override val isMiddleTableDefinition: Boolean = false
) : ImmutableProp {
    override val id = PropId.byIndex(0)
    override val mappedBy: ImmutableProp? = null
}

class NativeMutationPathTest {

    @Test
    fun testRootAndForwardPath() {
        val rootType = PathType("Root")
        val childType = PathType("Child")
        val root = MutationPath.root(rootType)
        assertEquals("<root>", root.toString())
        assertTrue(root.contains(rootType))
        assertFalse(root.contains(childType))
        val prop = PathProp(rootType, childType)
        assertEquals(false, root.contains(prop))
        val path = root.to(prop)
        assertEquals("<root>.child", path.toString())
        assertTrue(path.contains(prop))
        assertTrue(path.contains(childType))
        assertEquals("Root", path.export().rootTypeName)
        assertEquals(1, path.export().nodes.size)
        assertEquals("child", path.export().nodes[0].prop)
        assertEquals("Child", path.export().nodes[0].targetTypeName)

        val bad = PathProp(rootType, childType, "bad", ImmutablePropCategory.SCALAR)
        assertFailsWith<IllegalArgumentException> { root.to(bad) }
    }

    @Test
    fun testAffectedRowsAndCircularDeletionException() {
        val rootType = PathType("Root")
        val middle = PathProp(rootType, rootType, "middle", ImmutablePropCategory.REFERENCE, true)
        val map = mutableMapOf<AffectedTable, Int>()
        AffectedRows.add(map, rootType, 2)
        AffectedRows.add(map, rootType, 1)
        AffectedRows.add(map, rootType, 0)
        assertEquals(3, map[AffectedTable.of(rootType)])
        AffectedRows.add(map, MutationPath.root(rootType).to(middle), 4)
        assertEquals(4, map[AffectedTable.of(middle)])

        val error = CircularDeletionException(MutationPath.root(rootType), 42)
        assertEquals(42, error.id)
        assertTrue(error.message!!.contains("Circular deletion"))
        assertTrue(error.message!!.contains("Root"))
    }
}
