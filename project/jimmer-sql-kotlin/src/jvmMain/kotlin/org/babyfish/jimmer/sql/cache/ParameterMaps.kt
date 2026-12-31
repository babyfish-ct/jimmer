package org.babyfish.jimmer.sql.cache

import java.util.Collections
import java.util.SortedMap
import java.util.TreeMap

actual open class ParameterMaps {

    actual companion object {

        @JvmStatic
        actual fun <K, V> of(): SortedMap<K, V> =
            Collections.emptySortedMap()

        @JvmStatic
        actual fun <K, V> of(key: K, value: V): SortedMap<K, V> {
            if (value == null) {
                return Collections.emptySortedMap()
            }
            val map = TreeMap<K, V>()
            map[key] = value
            return map
        }

        @JvmStatic
        actual fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V
        ): SortedMap<K, V> {
            if (value1 == null && value2 == null) {
                return Collections.emptySortedMap()
            }
            val map = TreeMap<K, V>()
            if (value1 != null) {
                map[key1] = value1
            }
            if (value2 != null) {
                map[key2] = value2
            }
            return map
        }

        @JvmStatic
        actual fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V,
            key3: K, value3: V
        ): SortedMap<K, V> {
            if (value1 == null && value2 == null && value3 == null) {
                return Collections.emptySortedMap()
            }
            val map = TreeMap<K, V>()
            if (value1 != null) {
                map[key1] = value1
            }
            if (value2 != null) {
                map[key2] = value2
            }
            if (value3 != null) {
                map[key3] = value3
            }
            return map
        }
    }
}
