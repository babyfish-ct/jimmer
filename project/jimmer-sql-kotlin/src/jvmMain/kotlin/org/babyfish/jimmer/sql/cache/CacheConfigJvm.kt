package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.filter.impl.FilterManager
import org.babyfish.jimmer.sql.runtime.EntityManager

/*
 * JVM-specific convenience overload preserving the EntityManager/FilterManager build contract.
 */
fun CacheConfig.build(
    microServiceName: String?,
    entityManager: EntityManager,
    triggers: Triggers,
    filterManager: FilterManager,
    jsonCodec: JsonCodec
): Caches =
    build(
        microServiceName,
        { entityManager.getAllTypes(it) },
        triggers,
        { filterManager.getAffectedTypes(it) },
        jsonCodec
    )
