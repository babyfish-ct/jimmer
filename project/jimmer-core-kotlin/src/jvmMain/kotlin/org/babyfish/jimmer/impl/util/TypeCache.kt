package org.babyfish.jimmer.impl.util

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import java.util.function.Function

open class TypeCache<V>(
    private val creator: Function<ImmutableType, V>,
    private val nullable: Boolean
) {

    constructor(creator: Function<ImmutableType, V>) : this(creator, false)

    private val classCache: ClassCache<CacheSlots<ImmutableType, V>> =
        ClassCache { createSlots(it) }

    @Suppress("UNCHECKED_CAST")
    fun get(key: ImmutableType): V {
        val implementor = key as ImmutableTypeImplementor
        val cacheOwnerType = implementor.cacheOwnerType
        return classCache
            .get(cacheOwnerType.javaClass)
            .get(key, implementor.typeCacheSlot, creator) as V
    }

    private fun createSlots(javaClass: Class<*>): CacheSlots<ImmutableType, V> {
        val type = ImmutableType.get(javaClass) as ImmutableTypeImplementor
        return CacheSlots(type.typeCacheSlotCount, nullable)
    }
}
