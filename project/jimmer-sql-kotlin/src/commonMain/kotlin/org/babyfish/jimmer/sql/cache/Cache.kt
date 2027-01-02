package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.PlatformSortedMap

expect interface Cache<K, V> {

    fun type(): ImmutableType

    fun prop(): ImmutableProp?

    open fun get(key: K, env: CacheEnvironment<K, V>): V?

    fun getAll(keys: Collection<K>, env: CacheEnvironment<K, V>): Map<K, V>

    open fun delete(key: K)

    open fun delete(key: K, reason: Any?)

    open fun deleteAll(keys: Collection<K>)

    fun deleteAll(keys: Collection<K>, reason: Any?)

    interface Parameterized<K, V> : Cache<K, V> {

        open fun get(
            key: K,
            parameterMap: PlatformSortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): V?

        fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): Map<K, V>
    }
}
