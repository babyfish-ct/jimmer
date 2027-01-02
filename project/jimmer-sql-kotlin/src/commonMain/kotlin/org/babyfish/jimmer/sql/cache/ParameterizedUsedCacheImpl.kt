package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.compat.PlatformSortedMap

class ParameterizedUsedCacheImpl<K, V>(
    raw: Cache.Parameterized<K, V>,
    operator: CacheOperator?
) : UsedCacheImpl<K, V>(raw, operator), Cache.Parameterized<K, V> {

    @Suppress("UNCHECKED_CAST")
    override fun getAll(
        keys: Collection<K>,
        parameterMap: PlatformSortedMap<String, Any>,
        env: CacheEnvironment<K, V>
    ): Map<K, V> =
        loading {
            val valueMap = (raw as Cache.Parameterized<K, V>)
                .getAll(keys, parameterMap, env)
            for (value in valueMap.values) {
                validateResult(value)
            }
            valueMap
        }
}
