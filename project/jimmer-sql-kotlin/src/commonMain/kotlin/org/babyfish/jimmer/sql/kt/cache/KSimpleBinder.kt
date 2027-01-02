package org.babyfish.jimmer.sql.kt.cache

import org.babyfish.jimmer.sql.cache.chain.SimpleBinder
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap

interface KSimpleBinder<K, V> : SimpleBinder<K, V> {
    
    override fun getAll(keys: Collection<K>): Map<K, V>

    override fun setAll(map: Map<K, V>)

    override fun deleteAll(keys: Collection<K>, reason: Any?)
    
    interface Parameterized<K, V> : KSimpleBinder<K, V>, SimpleBinder.Parameterized<K, V> {

        override fun getAll(keys: Collection<K>): Map<K, V> =
            getAll(keys, emptyPlatformSortedMap())

        override fun setAll(map: Map<K, V>) {
            setAll(map, emptyPlatformSortedMap())
        }

        override fun getAll(keys: Collection<K>, parameterMap: PlatformSortedMap<String, Any>): Map<K, V>

        override fun setAll(map: Map<K, V>, parameterMap: PlatformSortedMap<String, Any>)

        override fun deleteAll(keys: Collection<K>, reason: Any?)
    }
}