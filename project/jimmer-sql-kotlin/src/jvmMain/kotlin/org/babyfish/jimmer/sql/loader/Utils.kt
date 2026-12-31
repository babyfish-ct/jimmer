package org.babyfish.jimmer.sql.loader

import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal object Utils {

    private val LOGGER: Logger = LoggerFactory.getLogger(Utils::class.java)

    @JvmStatic
    fun <K, V> mergeMap(vararg maps: Map<K, V>?): Map<K, V> {
        val nonNullMaps = maps.filterNotNull()
        if (nonNullMaps.isEmpty()) {
            return emptyMap()
        }
        if (nonNullMaps.size == 1) {
            return nonNullMaps[0]
        }
        val totalCount = nonNullMaps.sumOf { it.size }
        val finalMap = LinkedHashMap<K, V>((totalCount * 4 + 2) / 3)
        for (map in nonNullMaps) {
            finalMap.putAll(map)
        }
        return finalMap
    }

    @JvmStatic
    fun <K, T, V> joinMaps(map1: Map<K, T>, map2: Map<in T, V>): Map<K, V> {
        val map = LinkedHashMap<K, V>((map1.size * 4 + 2) / 3)
        for ((key, value) in map1) {
            val v = map2[value]
            if (v != null) {
                map[key] = v
            }
        }
        return map
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <K, T, V> joinMultiMapAndMap(
        map1: Map<K, List<T>?>,
        map2: Map<in T, V>,
        comparator: Comparator<*>?
    ): Map<K, List<V>> {
        val map = LinkedHashMap<K, List<V>>((map1.size * 4 + 2) / 3)
        for ((key, originalValues) in map1) {
            if (originalValues != null && originalValues.isNotEmpty()) {
                val values = ArrayList<V>()
                for (t in originalValues) {
                    values.add(map2[t] as V)
                }
                if (comparator != null) {
                    values.sortWith(comparator as Comparator<in V>)
                }
                map[key] = values
            }
        }
        return map
    }

    @JvmStatic
    fun <K, T, V> joinCollectionAndMap(
        c: Collection<K>,
        middleKeyExtractor: (K) -> T,
        map: Map<in T, V>
    ): Map<K, V> {
        val resultMap = LinkedHashMap<K, V>((c.size * 4 + 2) / 3)
        for (k in c) {
            val t = middleKeyExtractor(k)
            val v = map[t]
            if (v != null) {
                resultMap[k] = v
            }
        }
        return resultMap
    }

    @JvmStatic
    fun <K, V> toMap(
        keyExtractor: (V) -> K,
        values: Collection<V>
    ): Map<K, V> {
        val map = LinkedHashMap<K, V>((values.size * 4 + 2) / 3)
        for (value in values) {
            val key = keyExtractor(value)
            map[key] = value
        }
        if (map.size < values.size) {
            LOGGER.warn("Utils.toMap() meet duplicated keys, original collection: {}", values)
        }
        return map
    }

    @JvmStatic
    fun <K, V> toMultiMap(
        keyExtractor: (V) -> K,
        values: Collection<V>
    ): Map<K, List<V>> {
        val map = HashMap<K, MutableList<V>>()
        for (value in values) {
            val key = keyExtractor(value)
            if (key == null) {
                throw NullPointerException("element cannot be mapped to a null key")
            }
            map.getOrPut(key) { ArrayList() }.add(value)
        }
        return map
    }

    @JvmStatic
    fun <K, V> toTuples(key: K, values: Collection<V>): List<Tuple2<K, V>> {
        if (values.isEmpty()) {
            return emptyList()
        }
        val tuples = ArrayList<Tuple2<K, V>>(values.size)
        for (value in values) {
            tuples.add(Tuple2(key, value))
        }
        return tuples
    }

    @JvmStatic
    fun <K, V> toMap(key: K, values: Collection<V>): Map<K, V> {
        if (values.isEmpty()) {
            return emptyMap()
        }
        val map = LinkedHashMap<K, V>((values.size * 4 + 2) / 3)
        for (value in values) {
            map[key] = value
        }
        return map
    }
}
