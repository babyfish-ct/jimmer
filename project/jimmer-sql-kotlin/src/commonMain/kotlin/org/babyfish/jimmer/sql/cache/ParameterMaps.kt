package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

expect class ParameterMaps {
    companion object {
        fun <K, V> of(): PlatformSortedMap<K, V>

        fun <K, V> of(key: K, value: V): PlatformSortedMap<K, V>

        fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V
        ): PlatformSortedMap<K, V>

        fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V,
            key3: K, value3: V
        ): PlatformSortedMap<K, V>
    }
}
