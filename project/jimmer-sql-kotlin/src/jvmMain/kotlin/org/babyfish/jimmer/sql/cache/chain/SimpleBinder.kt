package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import java.util.Collections

actual interface SimpleBinder<K, V> : Binder<K> {

    actual fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    actual fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>)

    actual override fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    actual interface Parameterized<K, V> : SimpleBinder<K, V> {

        actual override open fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            getAll(keys, Collections.emptySortedMap())

        actual override open fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>) {
            setAll(map, Collections.emptySortedMap())
        }

        actual fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>

        actual fun setAll(
            map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>,
            parameterMap: PlatformSortedMap<String, Any>
        )
    }
}
