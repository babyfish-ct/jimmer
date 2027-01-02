package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap

private class MutableJSortedMap<K, V> : PlatformSortedMap<K, V>, MutableMap<K, V> by mutableMapOf()

actual open class ParameterMaps {

    actual companion object {

        actual fun <K, V> of(): PlatformSortedMap<K, V> =
            emptyPlatformSortedMap()

        actual fun <K, V> of(key: K, value: V): PlatformSortedMap<K, V> {
            if (value == null) {
                return emptyPlatformSortedMap()
            }
            val map = MutableJSortedMap<K, V>()
            map[key] = value
            return map
        }

        actual fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V
        ): PlatformSortedMap<K, V> {
            if (value1 == null && value2 == null) {
                return emptyPlatformSortedMap()
            }
            val map = MutableJSortedMap<K, V>()
            if (value1 != null) {
                map[key1] = value1
            }
            if (value2 != null) {
                map[key2] = value2
            }
            return map
        }

        actual fun <K, V> of(
            key1: K, value1: V,
            key2: K, value2: V,
            key3: K, value3: V
        ): PlatformSortedMap<K, V> {
            if (value1 == null && value2 == null && value3 == null) {
                return emptyPlatformSortedMap()
            }
            val map = MutableJSortedMap<K, V>()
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
