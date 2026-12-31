package org.babyfish.jimmer.impl.util

internal class LRUMap<K, V> : LinkedHashMap<K, V>((128 * 4 + 2) / 3, .75f, true) {

    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = true
}
