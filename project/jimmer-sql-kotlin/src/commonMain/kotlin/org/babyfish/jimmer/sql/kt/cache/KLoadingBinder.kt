package org.babyfish.jimmer.sql.kt.cache

import org.babyfish.jimmer.sql.cache.chain.CacheChain
import org.babyfish.jimmer.sql.cache.chain.LoadingBinder
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap

interface KLoadingBinder<K, V> : LoadingBinder<K, V> {

    override fun initialize(chain: CacheChain<K, V>)

    override fun getAll(keys: Collection<K>): Map<K, V>

    override fun deleteAll(keys: Collection<K>, reason: Any?)

    interface Parameterized<K, V> : LoadingBinder.Parameterized<K, V> {

        override fun initialize(chain: CacheChain.Parameterized<K, V>)

        override fun getAll(keys: Collection<K>): Map<K, V> =
            getAll(keys, emptyPlatformSortedMap())

        override fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): MutableMap<K, V>

        override fun deleteAll(keys: Collection<K>, reason: Any?)
    }
}