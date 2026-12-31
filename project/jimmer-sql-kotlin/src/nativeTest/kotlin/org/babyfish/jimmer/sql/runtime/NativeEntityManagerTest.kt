package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.platformClassOf

private class EmBase
private class EmSub
private class EmOther

class NativeEntityManagerTest {
    @Test
    fun testMetadataGraph() {
        val base = ImmutableType.newBuilder("1", EmBase::class)
            .id(0, "id", Int::class)
            .build()
        val sub = ImmutableType.newBuilder("1", EmSub::class, listOf(base))
            .id(0, "id", Int::class)
            .build()
        val other = ImmutableType.newBuilder("1", EmOther::class)
            .id(0, "id", Int::class)
            .add(1, "base", ImmutablePropCategory.REFERENCE, EmBase::class, false)
            .build()
        val manager = EntityManager(EmBase::class, EmSub::class, EmOther::class)
        val all = manager.getAllTypes(null)
        assertTrue(all.containsAll(listOf(base, sub, other)))
        assertEquals(base, manager.getType(EmBase::class))
        assertEquals(sub, manager.getTypeOrNull(EmSub::class))
        assertEquals(base, manager.getType(platformClassOf(EmBase::class)))
        assertEquals(sub, manager.getTypeOrNull(platformClassOf(EmSub::class)))
        assertEquals(all, manager.getAllTypes())
        assertEquals(base, manager.getType(EmBase::class.qualifiedName!!))
        assertEquals(base, manager.getTypeOrNull(EmBase::class.simpleName!!))
        assertEquals(listOf(sub), manager.getDirectDerivedTypes(base))
        assertEquals(listOf(sub), manager.getAllDerivedTypes(base))
        val backProp = manager.getAllBackProps(base).single()
        assertEquals("base", backProp.name)
        assertNotNull(manager.getDissociationInfo(base))
        assertEquals(false, manager.hasLogicalDeletedTypes(null))

        val combined = EntityManager.combine(
            EntityManager(EmBase::class, EmSub::class),
            EntityManager(EmOther::class)
        )
        assertTrue(combined.getAllTypes(null).containsAll(listOf(base, sub, other)))

        val viaPlatformClass = EntityManager(
            platformClassOf(EmBase::class),
            platformClassOf(EmSub::class),
            platformClassOf(EmOther::class)
        )
        assertTrue(viaPlatformClass.getAllTypes(null).containsAll(listOf(base, sub, other)))
        assertEquals(listOf(sub), viaPlatformClass.getDirectDerivedTypes(base))
    }
}
