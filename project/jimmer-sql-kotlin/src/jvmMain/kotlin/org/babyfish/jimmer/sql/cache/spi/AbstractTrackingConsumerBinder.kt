package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.slf4j.LoggerFactory

abstract class AbstractTrackingConsumerBinder<K> constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?
) : AbstractBinder<K>(type, prop) {

    companion object {
        private val LOGGER =
            LoggerFactory.getLogger(AbstractTrackingConsumerBinder::class.java)
    }

    init {
        if (tracker != null) {
            tracker.addInvalidateListener(InvalidateListenerImpl())
            tracker.addReconnectListener(ReconnectListenerImpl())
        }
    }

    protected abstract fun invalidateAll()

    private inner class InvalidateListenerImpl : CacheTracker.InvalidationListener {

        @Suppress("UNCHECKED_CAST")
        override fun onInvalidate(event: CacheTracker.InvalidateEvent) {
            val match = if (event.prop != null) {
                prop === event.prop
            } else {
                type === event.type && prop == null
            }
            if (match) {
                deleteAll(event.ids as Collection<K>, null)
            }
        }
    }

    private inner class ReconnectListenerImpl : CacheTracker.ReconnectListener {

        override fun onReconnect() {
            if (LOGGER.isInfoEnabled) {
                LOGGER.info(
                    "Cache.DeleteAll > {}",
                    this@AbstractTrackingConsumerBinder.toString(true)
                )
            }
            invalidateAll()
        }
    }
}
