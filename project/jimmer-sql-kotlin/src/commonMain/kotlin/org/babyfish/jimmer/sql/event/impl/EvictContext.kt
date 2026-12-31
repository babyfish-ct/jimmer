package org.babyfish.jimmer.sql.event.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutablePropOpposite
import org.babyfish.jimmer.sql.compat.PlatformRunnable
import org.babyfish.jimmer.sql.compat.PlatformThreadLocal

open class EvictContext {

    private val items = mutableSetOf<EvictItem>()

    private val disabledAssociations = mutableSetOf<ImmutableProp>()

    open fun add(type: ImmutableType, id: Any?): Boolean =
        items.add(EvictItem(type, id))

    open fun add(prop: ImmutableProp, id: Any?): Boolean {
        if (disabledAssociations.contains(prop)) {
            return false
        }
        return items.add(EvictItem(prop, id))
    }

    open fun disable(prop: ImmutableProp) {
        this.disabledAssociations.add(prop)
        val opposite = immutablePropOpposite(prop)
        if (opposite != null) {
            this.disabledAssociations.add(opposite)
        }
    }

    open fun isAllowed(prop: ImmutableProp): Boolean =
        !disabledAssociations.contains(prop)

    private class EvictItem(
        val meta: Any,
        val sourceId: Any?
    ) {

        override fun hashCode(): Int {
            var result = sourceId!!.hashCode()
            result = 31 * result + meta.hashCode()
            return result
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as EvictItem
            if (sourceId != other.sourceId) return false
            return meta == other.meta
        }

        override fun toString(): String =
            "EvictItem{" +
                "sourceId=" + sourceId +
                ", meta=" + meta +
                '}'
    }

    companion object {

        private val LOCAL = PlatformThreadLocal<EvictContext>()

        fun execute(block: PlatformRunnable) {
            val ctx = LOCAL.get()
            if (ctx != null) {
                block.run()
            } else {
                val newCtx = EvictContext()
                LOCAL.set(newCtx)
                try {
                    block.run()
                } finally {
                    LOCAL.remove()
                }
            }
        }

        fun get(): EvictContext? =
            LOCAL.get()
    }
}
