package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp

open class CompositeCacheAbandonedCallback(
    callbacks: Collection<CacheAbandonedCallback>
) : CacheAbandonedCallback {

    private val callbacks: Array<CacheAbandonedCallback> = callbacks.toTypedArray()

    override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
        for (callback in this.callbacks) {
            callback.abandoned(prop, reason)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as CompositeCacheAbandonedCallback
        return callbacks.contentEquals(other.callbacks)
    }

    override fun hashCode(): Int =
        callbacks.contentHashCode()

    companion object {

        fun combine(callbacks: Collection<CacheAbandonedCallback?>): CacheAbandonedCallback? {
            val set = linkedSetOf<CacheAbandonedCallback>()
            for (callback in callbacks) {
                if (callback != null) {
                    set.add(callback)
                }
            }
            return when (set.size) {
                0 -> null
                1 -> set.iterator().next()
                else -> CompositeCacheAbandonedCallback(set)
            }
        }
    }
}
