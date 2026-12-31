package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.cache.Cache
import java.util.ArrayList

open class ChainCacheBuilder<K, V> {

    private val binders = ArrayList<Binder<K>>()

    private var hasParameterizedBinder: Boolean? = null

    private var hasLockableBinder = false

    private val trackingMode = Binder.TrackingMode.NONE

    fun add(binder: LoadingBinder<K, V>?): ChainCacheBuilder<K, V> {
        if (binder != null) {
            if (hasParameterizedBinder == true) {
                throw IllegalStateException(
                    "Parameterized binder and normal binder cannot be mixed"
                )
            }
            hasParameterizedBinder = false
            validateNewBinder(binder)
            binders.add(binder)
        }
        return this
    }

    fun add(binder: LoadingBinder.Parameterized<K, V>?): ChainCacheBuilder<K, V> {
        if (binder != null) {
            if (hasParameterizedBinder == false) {
                throw IllegalStateException(
                    "Parameterized binder and normal binder cannot be mixed"
                )
            }
            hasParameterizedBinder = true
            validateNewBinder(binder)
            binders.add(binder)
        }
        return this
    }

    fun add(binder: SimpleBinder<K, V>?): ChainCacheBuilder<K, V> {
        if (binder != null) {
            val isParameterized = binder is SimpleBinder.Parameterized<*, *>
            if (hasParameterizedBinder != null && hasParameterizedBinder != isParameterized) {
                throw IllegalStateException(
                    "Parameterized binder and normal binder cannot be mixed"
                )
            }
            hasParameterizedBinder = isParameterized
            validateNewBinder(binder)
            binders.add(binder)
        }
        return this
    }

    private fun validateNewBinder(binder: Binder<K>) {
        if (binder is LockedBinder<*, *>) {
            hasLockableBinder = true
        } else if (hasLockableBinder) {
            throw IllegalStateException(
                "Non-lockable binder cannot be added after lockable binder"
            )
        }
        when (binder.tracingMode()) {
            Binder.TrackingMode.NONE, Binder.TrackingMode.CONSUMER -> {
                if (trackingMode != Binder.TrackingMode.NONE) {
                    throw IllegalStateException(
                        "The binder with the tracking mode \"" +
                            binder.tracingMode() +
                            "\" cannot be added " +
                            "after lockable binder with the tracking mode \"" +
                            trackingMode.name +
                            "\""
                    )
                }
            }
            Binder.TrackingMode.PRODUCER -> {
                if (trackingMode != Binder.TrackingMode.CONSUMER && trackingMode != Binder.TrackingMode.NONE) {
                    throw IllegalStateException(
                        "The binder with the tracking mode \"" +
                            binder.tracingMode() +
                            "\" cannot be added " +
                            "after lockable binder with the tracking mode \"" +
                            trackingMode.name +
                            "\""
                    )
                }
            }
        }
    }

    fun build(): Cache<K, V> {
        val binders = this.binders
        if (binders.isEmpty()) {
            return nullValue()
        }
        return if (hasParameterizedBinder == true) {
            ParameterizedChainCacheImpl<K, V>(binders)
        } else {
            ChainCacheImpl<K, V>(binders)
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> nullValue(): T = null as T
