package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap

actual interface SimpleBinder<K, V> : Binder<K> {

    actual fun getAll(keys: Collection<K>): Map<K, V>

    actual fun setAll(map: Map<K, V>)

    actual override fun deleteAll(keys: Collection<K>, reason: Any?)

    actual interface Parameterized<K, V> : SimpleBinder<K, V> {

        actual override open fun getAll(keys: Collection<K>): Map<K, V> =
            getAll(keys, emptyPlatformSortedMap())

        actual override open fun setAll(map: Map<K, V>) {
            setAll(map, emptyPlatformSortedMap())
        }

        actual fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>

        actual fun setAll(
            map: Map<K, V>,
            parameterMap: PlatformSortedMap<String, Any>
        )
    }
}
