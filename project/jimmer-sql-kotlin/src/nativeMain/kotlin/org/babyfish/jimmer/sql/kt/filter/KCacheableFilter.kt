package org.babyfish.jimmer.sql.kt.filter

import org.babyfish.jimmer.sql.cache.PropCacheInvalidator
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.event.EntityEvent

interface KCacheableFilter<E : Any> : KFilter<E>, PropCacheInvalidator {
    fun getParameters(): PlatformSortedMap<String, Any>?
    fun isAffectedBy(e: EntityEvent<*>): Boolean
}
