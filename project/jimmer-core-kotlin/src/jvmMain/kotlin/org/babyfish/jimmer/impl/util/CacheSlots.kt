package org.babyfish.jimmer.impl.util

import java.util.concurrent.atomic.AtomicReferenceArray
import java.util.function.Function

internal class CacheSlots<K : Any, V>(
    slotCount: Int,
    private val nullable: Boolean
) {

    private val values = AtomicReferenceArray<Any?>(slotCount)

    @Suppress("UNCHECKED_CAST")
    fun get(key: K, slot: Int, creator: Function<K, V>): V? {
        var value = values.get(slot)
        if (value == null) {
            val created = creator.apply(key)
            if (created == null && !nullable) {
                throw IllegalStateException(
                    "The creator cannot return null because current cache does not accept null values"
                )
            }
            val newValue: Any = created ?: NULL
            value = if (values.compareAndSet(slot, null, newValue)) {
                newValue
            } else {
                values.get(slot)
            }
        }
        return if (value !== NULL) value as V? else null
    }

    companion object {
        private val NULL = Any()
    }
}
