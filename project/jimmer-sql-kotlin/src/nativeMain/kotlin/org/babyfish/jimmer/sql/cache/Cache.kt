package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.PlatformSortedMap

actual interface Cache<K, V> {

    actual fun type(): ImmutableType

    actual fun prop(): ImmutableProp?

    actual open fun get(key: K, env: CacheEnvironment<K, V>): V? =
        getAll(setOf(key), env)[key]

    actual fun getAll(keys: Collection<K>, env: CacheEnvironment<K, V>): Map<K, V>

    actual open fun delete(key: K) {
        deleteAll(setOf(key), null)
    }

    actual open fun delete(key: K, reason: Any?) {
        deleteAll(setOf(key), reason)
    }

    actual open fun deleteAll(keys: Collection<K>) {
        deleteAll(keys, null)
    }

    actual fun deleteAll(keys: Collection<K>, reason: Any?)

    actual interface Parameterized<K, V> : Cache<K, V> {

        actual open fun get(
            key: K,
            parameterMap: PlatformSortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): V? =
            getAll(setOf(key), parameterMap, env)[key]

        actual fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): Map<K, V>
    }
}
