package org.babyfish.jimmer.sql.cache.chain

import java.util.Collections
import java.util.SortedMap

interface SimpleBinder<K, V> : Binder<K> {

    fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>)

    override fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    interface Parameterized<K, V> : SimpleBinder<K, V> {

        override fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            getAll(keys, Collections.emptySortedMap())

        override fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>) {
            setAll(map, Collections.emptySortedMap())
        }

        fun getAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V>

        fun setAll(
            map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>,
            parameterMap: SortedMap<String, Any>
        )
    }
}
