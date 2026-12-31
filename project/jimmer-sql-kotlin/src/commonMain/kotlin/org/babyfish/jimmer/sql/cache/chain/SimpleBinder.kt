package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

expect interface SimpleBinder<K, V> : Binder<K> {

    fun getAll(keys: Collection<K>): Map<K, V>

    fun setAll(map: Map<K, V>)

    override fun deleteAll(keys: Collection<K>, reason: Any?)

    interface Parameterized<K, V> : SimpleBinder<K, V> {

        override open fun getAll(keys: Collection<K>): Map<K, V>

        override open fun setAll(map: Map<K, V>)

        fun getAll(
            keys: Collection<K>,
            parameterMap: PlatformSortedMap<String, Any>
        ): Map<K, V>

        fun setAll(
            map: Map<K, V>,
            parameterMap: PlatformSortedMap<String, Any>
        )
    }
}
