package org.babyfish.jimmer.sql.cache.chain

import java.util.Collections
import java.util.SortedMap

interface LoadingBinder<K, V> : Binder<K> {

    fun initialize(chain: CacheChain<K, V>)

    fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    interface Parameterized<K, V> : Binder<K> {

        fun initialize(chain: CacheChain.Parameterized<K, V>)

        fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            getAll(keys, Collections.emptySortedMap())

        fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V>
    }
}
