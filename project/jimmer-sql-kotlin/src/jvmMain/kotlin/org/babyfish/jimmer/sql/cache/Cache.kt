package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.util.Collections
import java.util.SortedMap

actual interface Cache<K, V> {

    actual fun type(): ImmutableType

    actual fun prop(): ImmutableProp?

    actual open fun get(key: K, env: CacheEnvironment<K, V>): V? =
        getAll(Collections.singleton(key), env)[key]

    actual fun getAll(keys: Collection<@JvmSuppressWildcards K>, env: CacheEnvironment<K, V>): Map<K, V>

    actual open fun delete(key: K) {
        deleteAll(Collections.singleton(key), null)
    }

    actual open fun delete(key: K, reason: Any?) {
        deleteAll(Collections.singleton(key), reason)
    }

    actual open fun deleteAll(keys: Collection<@JvmSuppressWildcards K>) {
        deleteAll(keys, null)
    }

    actual fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    actual interface Parameterized<K, V> : Cache<K, V> {

        actual open fun get(
            key: K,
            parameterMap: SortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): V? =
            getAll(Collections.singleton(key), parameterMap, env)[key]

        actual fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): Map<K, V>
    }
}
