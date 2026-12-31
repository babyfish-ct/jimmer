package org.babyfish.jimmer.sql.kt.common.model.tree

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.kt.common.model.tree.dto.TreeNodeInput
import org.babyfish.jimmer.sql.kt.common.model.tree.dto.TreeNodeView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun node(
    id: Long,
    name: String,
    parent: TreeNode? = null,
    childNodes: List<TreeNode> = emptyList()
): TreeNode = new(TreeNode::class).by {
    this.id = id
    this.name = name
    this.parent = parent
    this.childNodes = childNodes
}

class CommonTreeModelTest {

    @Test
    fun testTreeMetadataAndSelfReference() {
        val root = node(1L, "root")
        val child = node(2L, "child", parent = root)
        val loadedRoot = node(1L, "root", childNodes = listOf(child))
        assertEquals(1L, loadedRoot.id)
        assertEquals("root", loadedRoot.name)
        assertNull(loadedRoot.parent)
        assertEquals(1, loadedRoot.childNodes.size)
        assertEquals("child", loadedRoot.childNodes.single().name)
        assertEquals(1L, loadedRoot.childNodes.single().parent?.id)

        val type = (loadedRoot as ImmutableSpi).__type()
        assertEquals(setOf("id", "name", "parent", "childNodes"), type.props.keys)
        assertEquals(ImmutablePropCategory.REFERENCE, type.getProp("parent").category)
        assertEquals(ImmutablePropCategory.REFERENCE_LIST, type.getProp("childNodes").category)
        assertEquals(type, type.getProp("parent").targetType)
        assertEquals(type, type.getProp("childNodes").targetType)
        assertEquals("parent", type.getProp("childNodes").mappedBy?.name)
        assertEquals("id", TreeNodeProps.ID.unwrap().name)
        assertEquals("name", TreeNodeProps.NAME.unwrap().name)
        assertEquals("parent", TreeNodeProps.PARENT.unwrap().name)
        assertEquals("childNodes", TreeNodeProps.CHILD_NODES.unwrap().name)
    }

    @Test
    fun testTreeNodeViewDto() {
        val root = node(
            1L,
            "root",
            childNodes = listOf(node(2L, "child"))
        )
        val view = TreeNodeView(root)
        assertEquals(1L, view.id)
        assertEquals("root", view.name)
        assertNull(view.parent)
        assertEquals(1, view.childNodes.size)
        assertEquals("child", view.childNodes.single().name)

        val direct = TreeNodeView(
            2L,
            "child",
            TreeNodeView.TargetOf_parent(1L, "root"),
            listOf(TreeNodeView.TargetOf_childNodes(3L, "leaf"))
        )
        assertEquals(1L, direct.parent?.id)
        assertEquals("root", direct.parent?.name)
        assertEquals(3L, direct.childNodes.single().id)
        val copy = direct.copy(name = "copy")
        assertEquals("copy", copy.name)
        assertEquals("child", direct.name)
        assertEquals(
            direct,
            TreeNodeView(
                2L,
                "child",
                TreeNodeView.TargetOf_parent(1L, "root"),
                listOf(TreeNodeView.TargetOf_childNodes(3L, "leaf"))
            )
        )
        assertTrue(direct.toString().contains("TreeNodeView("))
        val entity = direct.toEntity()
        assertEquals(2L, entity.id)
        assertEquals("child", entity.name)
        assertEquals(1L, entity.parent?.id)
        assertEquals(3L, entity.childNodes.single().id)
        assertNotNull(TreeNodeView.METADATA)
    }

    @Test
    fun testTreeNodeInputDto() {
        val input = TreeNodeInput(2L, "child", 1L)
        assertEquals(1L, input.parentId)
        val entity = input.toEntity()
        assertEquals(2L, entity.id)
        assertEquals("child", entity.name)
        assertEquals(1L, entity.parent?.id)
        val copy = input.copy(name = "copy", parentId = null)
        assertEquals("copy", copy.name)
        assertNull(copy.parentId)
        assertEquals("child", input.name)
        val noParent = TreeNodeInput(3L, "root", null)
        assertNull(noParent.toEntity().parent)
        assertNotNull(TreeNodeInput.METADATA)
    }
}
