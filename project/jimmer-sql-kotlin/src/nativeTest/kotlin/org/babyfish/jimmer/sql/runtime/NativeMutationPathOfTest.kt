package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.exception.SaveException

private class ExportParent
private class ExportChild

class NativeMutationPathOfTest {
    @Test
    fun testExportedPathRoundTrip() {
        val child = ImmutableType.newBuilder("1", ExportChild::class)
            .id(0, "id", Int::class)
            .build()
        val parent = ImmutableType.newBuilder("1", ExportParent::class)
            .id(0, "id", Int::class)
            .add(1, "exportChild", ImmutablePropCategory.REFERENCE, ExportChild::class, true)
            .build()
        val prop = parent.props.getValue("exportChild")
        val path = MutationPath.root(parent).to(prop)
        val exported = path.export()
        val restored = MutationPath.of(exported)
        assertSame(child, restored.type)
        assertTrue(restored.contains(prop))
        assertEquals("<root>.exportChild", restored.toString())
        assertEquals(exported.rootTypeName, restored.export().rootTypeName)
        assertEquals(exported.nodes[0].prop, restored.export().nodes[0].prop)

        val fromExported = SaveException.NullTarget(exported, "missing")
        assertSame(child, fromExported.path.type)
    }
}
