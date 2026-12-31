package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.util.Collections
import java.util.SortedMap

interface Cache<K, V> {

    fun type(): ImmutableType

    fun prop(): ImmutableProp?

    fun get(key: K, env: CacheEnvironment<K, V>): V? =
        getAll(Collections.singleton(key), env)[key]

    fun getAll(keys: Collection<@JvmSuppressWildcards K>, env: CacheEnvironment<K, V>): Map<K, V>

    fun delete(key: K) {
        deleteAll(Collections.singleton(key), null)
    }

    fun delete(key: K, reason: Any?) {
        deleteAll(Collections.singleton(key), reason)
    }

    fun deleteAll(keys: Collection<@JvmSuppressWildcards K>) {
        deleteAll(keys, null)
    }

    fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    interface Parameterized<K, V> : Cache<K, V> {

        fun get(
            key: K,
            parameterMap: SortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): V? =
            getAll(Collections.singleton(key), parameterMap, env)[key]

        fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>,
            env: CacheEnvironment<K, V>
        ): Map<K, V>
    }
}
