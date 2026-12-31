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
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.meta.MetadataStrategy

private class DiscType : ImmutableType {
    override val version = "1"
    override val kotlinClass = Any::class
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
}

private class DiscProp(
    override val category: ImmutablePropCategory,
    override val dissociateAction: DissociateAction = DissociateAction.LAX,
    override val targetType: ImmutableType = DiscType()
) : ImmutableProp {
    override val id = PropId.byIndex(0)
    override val name = "prop"
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition = false
    override val declaringType: ImmutableType = targetType
}

class NativeDissociationInfoTest {

    @Test
    fun testConstructionAndEquality() {
        val prop = DiscProp(ImmutablePropCategory.SCALAR)
        val info = DissociationInfo(listOf(prop), emptyList())
        assertEquals(listOf(prop), info.props)
        assertEquals(emptyList(), info.backProps)
        assertEquals(info, DissociationInfo(listOf(prop), emptyList()))
        assertEquals(info.hashCode(), DissociationInfo(listOf(prop), emptyList()).hashCode())
        assertTrue(info.toString().contains("props=["))
        assertFalse(info == DissociationInfo(emptyList(), emptyList()))
        assertFailsWith<NullPointerException> { DissociationInfo(null, emptyList()) }
        assertFailsWith<NullPointerException> { DissociationInfo(emptyList(), null) }
    }

    @Test
    fun testDirectDeletability() {
        val strategy = MetadataStrategy(null, null, null, null, null, null)
        val scalar = DiscProp(ImmutablePropCategory.SCALAR)
        assertTrue(DissociationInfo(listOf(scalar), emptyList()).isDirectlyDeletable(strategy))
        val laxRef = DiscProp(ImmutablePropCategory.REFERENCE, DissociateAction.LAX)
        assertTrue(DissociationInfo(emptyList(), listOf(laxRef)).isDirectlyDeletable(strategy))
        val noneRef = DiscProp(ImmutablePropCategory.REFERENCE, DissociateAction.NONE)
        assertFalse(DissociationInfo(emptyList(), listOf(noneRef)).isDirectlyDeletable(strategy))
        val checkRef = DiscProp(ImmutablePropCategory.REFERENCE, DissociateAction.CHECK)
        assertFalse(DissociationInfo(emptyList(), listOf(checkRef)).isDirectlyDeletable(strategy))
    }
}
