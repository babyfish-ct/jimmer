package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import java.util.Arrays
import java.util.LinkedHashSet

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
        if (other == null || javaClass != other.javaClass) return false
        other as CompositeCacheAbandonedCallback
        return Arrays.equals(callbacks, other.callbacks)
    }

    override fun hashCode(): Int =
        Arrays.hashCode(callbacks)

    companion object {

        @JvmStatic
        fun combine(callbacks: Collection<CacheAbandonedCallback?>): CacheAbandonedCallback? {
            val set = LinkedHashSet<CacheAbandonedCallback>((callbacks.size * 4 + 2) / 3)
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
