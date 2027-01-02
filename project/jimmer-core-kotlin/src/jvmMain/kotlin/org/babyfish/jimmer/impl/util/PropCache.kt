package org.babyfish.jimmer.impl.util

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.spi.ImmutablePropImplementor
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import java.util.function.Function

open class PropCache<V>(
    private val creator: Function<ImmutableProp, V>,
    private val nullable: Boolean
) {

    constructor(creator: Function<ImmutableProp, V>) : this(creator, false)

    private val classCache: ClassCache<CacheSlots<ImmutableProp, V>> =
        ClassCache { createSlots(it) }

    @Suppress("UNCHECKED_CAST")
    fun get(key: ImmutableProp): V {
        val implementor = key as ImmutablePropImplementor
        val cacheOwnerType = implementor.cacheOwnerType
        return classCache
            .get(cacheOwnerType.javaClass)
            .get(key, implementor.propCacheSlot, creator) as V
    }

    private fun createSlots(javaClass: Class<*>): CacheSlots<ImmutableProp, V> {
        val type = ImmutableType.get(javaClass) as ImmutableTypeImplementor
        return CacheSlots(type.propCacheSlotCount, nullable)
    }
}
