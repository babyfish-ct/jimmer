package org.babyfish.jimmer.sql.cache

interface UsedCache<K, V> : Cache<K, V> {

    interface Parameterized<K, V> : UsedCache<K, V>
}
