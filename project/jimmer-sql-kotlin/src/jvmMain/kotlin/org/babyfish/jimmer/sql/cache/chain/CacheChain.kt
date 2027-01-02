package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

actual interface CacheChain<K, V> {

    actual fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    actual interface Parameterized<K, V> {

        actual fun loadAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>
    }
}
