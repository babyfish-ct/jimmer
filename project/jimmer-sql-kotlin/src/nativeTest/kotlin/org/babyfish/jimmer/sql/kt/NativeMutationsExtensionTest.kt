package org.babyfish.jimmer.sql.kt

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.runtime.MutationPath

private class MutationExtModel
private class MutationExtOther

class NativeMutationsExtensionTest {
    @Test
    fun testMutationPathContainsType() {
        val type = ImmutableType.newBuilder("1", MutationExtModel::class)
            .id(0, "id", Int::class)
            .build()
        ImmutableType.newBuilder("1", MutationExtOther::class)
            .id(0, "id", Int::class)
            .build()
        val root = MutationPath.root(type)
        assertTrue(root.contains(MutationExtModel::class))
        assertFalse(root.contains(MutationExtOther::class))
    }
}
