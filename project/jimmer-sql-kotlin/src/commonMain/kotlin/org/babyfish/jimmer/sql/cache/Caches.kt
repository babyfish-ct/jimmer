package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.immutableTypeOf
import org.babyfish.jimmer.sql.event.DatabaseEvent

interface Caches {

    fun <K, V> getObjectCache(type: PlatformClass<V>): Cache<K, V>? =
        getObjectCache(immutableTypeOf(type))

    fun <K, V> getObjectCache(type: ImmutableType): Cache<K, V>?

    fun <K, V> getPropertyCache(prop: TypedProp<*, *>): Cache<K, V>? =
        getPropertyCache(prop.unwrap())

    fun <K, V> getPropertyCache(prop: ImmutableProp): Cache<K, V>?

    val abandonedCallback: CacheAbandonedCallback?

    fun isAffectedBy(e: DatabaseEvent): Boolean
}
