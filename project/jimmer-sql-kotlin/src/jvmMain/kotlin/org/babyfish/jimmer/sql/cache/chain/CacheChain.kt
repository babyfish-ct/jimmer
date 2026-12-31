package org.babyfish.jimmer.sql.cache.chain

import java.util.SortedMap

interface CacheChain<K, V> {

    fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    interface Parameterized<K, V> {

        fun loadAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V>
    }
}
