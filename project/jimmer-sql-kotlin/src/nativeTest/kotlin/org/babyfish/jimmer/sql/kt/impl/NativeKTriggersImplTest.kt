package org.babyfish.jimmer.sql.kt.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.AssociationListener
import org.babyfish.jimmer.sql.event.impl.TriggersImpl

private class KTriggersType : ImmutableType {
    override val version = "1"
    override val kotlinClass = KTriggersModel::class
    override val superTypes: Set<ImmutableType> get() = emptySet()
    override val draftFactory: ((DraftContext?, Any?) -> DraftSpi)? = null
    override val props: Map<String, ImmutableProp> get() = emptyMap()
    override val idProp: ImmutableProp get() = KTriggersProp(this)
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

private class KTriggersModel

private class KTriggersProp(override val declaringType: ImmutableType) : ImmutableProp {
    override val id = PropId.byIndex(0)
    override val name = "id"
    override val mappedBy: ImmutableProp? = null
    override val isMiddleTableDefinition = false
    override val category = ImmutablePropCategory.REFERENCE
    override val targetType: ImmutableType get() = declaringType
    override val elementClass = String::class
    override val isId = true
}

class NativeKTriggersImplTest {

    @Test
    fun testKTriggersFacade() {
        val type = KTriggersType()
        val triggers = TriggersImpl(false)
        val impl = KTriggersImpl(triggers)
        assertEquals(false, impl.isTransaction)

        val events = mutableListOf<AssociationEvent>()
        val listener = AssociationListener { events += it }
        val prop = KTriggersProp(type)
        impl.addAssociationListener(prop, listener)
        impl.fireAssociationEvict(prop, "1", null, "evict")
        assertEquals(1, events.size)
        assertEquals("1", events[0].sourceId)
        impl.removeAssociationListener(prop, listener)
        impl.fireAssociationEvict(prop, "1", null, "evict-2")
        assertEquals(1, events.size)
    }
}
