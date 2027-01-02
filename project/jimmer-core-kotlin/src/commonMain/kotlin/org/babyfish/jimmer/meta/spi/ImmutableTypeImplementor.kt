package org.babyfish.jimmer.meta.spi

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface ImmutableTypeImplementor {

    val cacheOwnerType: ImmutableType

    val typeCacheSlot: Int

    val typeCacheSlotCount: Int

    val propCacheSlotCount: Int

    val fakeUpdateProp: ImmutableProp?
}
