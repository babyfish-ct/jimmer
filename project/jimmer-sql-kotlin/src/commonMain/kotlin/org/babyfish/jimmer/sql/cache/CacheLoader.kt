package org.babyfish.jimmer.sql.cache

expect fun interface CacheLoader<K, V> {

    fun loadAll(keys: Collection<K>): Map<K, V>

    companion object
}
