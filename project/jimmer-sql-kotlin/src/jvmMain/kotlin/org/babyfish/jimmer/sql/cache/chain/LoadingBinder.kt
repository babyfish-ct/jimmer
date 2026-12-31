package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import java.util.Collections

actual interface LoadingBinder<K, V> : Binder<K> {

    actual fun initialize(chain: CacheChain<K, V>)

    actual fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    actual interface Parameterized<K, V> : Binder<K> {

        actual fun initialize(chain: CacheChain.Parameterized<K, V>)

        actual fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            getAll(keys, Collections.emptySortedMap())

        actual fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>
    }
}
