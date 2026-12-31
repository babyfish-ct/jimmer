package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

expect interface LoadingBinder<K, V> : Binder<K> {

    fun initialize(chain: CacheChain<K, V>)

    fun getAll(keys: Collection<K>): Map<K, V>

    interface Parameterized<K, V> : Binder<K> {

        fun initialize(chain: CacheChain.Parameterized<K, V>)

        open fun getAll(keys: Collection<K>): Map<K, V>

        fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>
    }
}
