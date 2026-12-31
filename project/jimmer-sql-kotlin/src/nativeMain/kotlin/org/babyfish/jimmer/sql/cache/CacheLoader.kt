package org.babyfish.jimmer.sql.cache

actual fun interface CacheLoader<K, V> {

    actual fun loadAll(keys: Collection<K>): Map<K, V>

    actual companion object
}
