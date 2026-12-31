package org.babyfish.jimmer.meta.spi

import org.babyfish.jimmer.meta.ImmutableType
import java.lang.reflect.Method

interface ImmutablePropImplementor {

    val cacheOwnerType: ImmutableType

    val propCacheSlot: Int

    val associationOrdinal: Int

    val javaGetter: Method?
}
