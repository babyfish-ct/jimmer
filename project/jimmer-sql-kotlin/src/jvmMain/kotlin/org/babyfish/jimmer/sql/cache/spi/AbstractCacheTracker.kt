package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.sql.cache.CacheTracker
import java.util.concurrent.CopyOnWriteArrayList

abstract class AbstractCacheTracker : CacheTracker {

    @JvmField
    protected val invalidationListeners: MutableList<CacheTracker.InvalidationListener> =
        CopyOnWriteArrayList<CacheTracker.InvalidationListener>()

    @JvmField
    protected val reconnectListeners: MutableList<CacheTracker.ReconnectListener> =
        CopyOnWriteArrayList<CacheTracker.ReconnectListener>()

    private val firerImpl: CacheTracker.Firer = FirerImpl()

    override fun addInvalidateListener(listener: CacheTracker.InvalidationListener?) {
        if (listener != null) {
            invalidationListeners.add(listener)
        }
    }

    override fun removeInvalidateListener(listener: CacheTracker.InvalidationListener?) {
        if (listener != null) {
            invalidationListeners.remove(listener)
        }
    }

    override fun addReconnectListener(listener: CacheTracker.ReconnectListener?) {
        if (listener != null) {
            reconnectListeners.add(listener)
        }
    }

    override fun removeReconnectListener(listener: CacheTracker.ReconnectListener?) {
        if (listener != null) {
            reconnectListeners.remove(listener)
        }
    }

    override fun firer(): CacheTracker.Firer = firerImpl

    override fun publisher(): CacheTracker.Publisher = PublisherImpl()

    protected abstract fun publishInvalidationEvent(event: CacheTracker.InvalidateEvent)

    private inner class FirerImpl : CacheTracker.Firer {

        override fun invalidate(message: CacheTracker.InvalidateEvent) {
            val rethrow = Rethrow()
            for (listener in invalidationListeners) {
                try {
                    listener.onInvalidate(message)
                } catch (ex: RuntimeException) {
                    rethrow.set(ex)
                } catch (ex: Error) {
                    rethrow.set(ex)
                }
            }
            rethrow.execute()
        }

        override fun reconnect() {
            val rethrow = Rethrow()
            for (listener in reconnectListeners) {
                try {
                    listener.onReconnect()
                } catch (ex: RuntimeException) {
                    rethrow.set(ex)
                } catch (ex: Error) {
                    rethrow.set(ex)
                }
            }
            rethrow.execute()
        }
    }

    private inner class PublisherImpl : CacheTracker.Publisher {

        override fun invalidate(event: CacheTracker.InvalidateEvent) {
            publishInvalidationEvent(event)
        }
    }

    private class Rethrow {

        private var ex: Throwable? = null

        fun set(ex: Throwable) {
            if (this.ex != null) {
                return
            }
            if (ex !is RuntimeException && ex !is Error) {
                throw IllegalArgumentException("ex is neither RuntimeException nor Error")
            }
            this.ex = ex
        }

        fun execute() {
            val ex = this.ex
            if (ex is RuntimeException) {
                throw ex
            }
            if (ex is Error) {
                throw ex
            }
        }
    }
}
