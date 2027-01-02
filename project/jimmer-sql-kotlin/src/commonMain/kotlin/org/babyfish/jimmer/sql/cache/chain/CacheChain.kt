package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

expect interface CacheChain<K, V> {

    fun loadAll(keys: Collection<K>): Map<K, V>

    interface Parameterized<K, V> {

        fun loadAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>
    }
}
