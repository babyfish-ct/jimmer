package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker

abstract class AbstractTrackingProducerBinder<K>(
    type: ImmutableType?,
    prop: ImmutableProp?,
    private val tracker: CacheTracker?
) : AbstractBinder<K>(type, prop) {

    final override fun deleteAllImpl(keys: Collection<K>) {
        deleteAllKeys(keys)
        val tracker = tracker ?: return
        val ids: Set<*> = if (keys is Set<*>) keys else linkedSetOf<K>().apply { addAll(keys) }
        val prop = prop
        if (prop != null) {
            tracker.publisher().invalidate(CacheTracker.InvalidateEvent(prop, ids))
        } else {
            val type = type!!
            tracker.publisher().invalidate(CacheTracker.InvalidateEvent(type, ids))
        }
    }

    protected abstract fun deleteAllKeys(keys: Collection<K>)
}
