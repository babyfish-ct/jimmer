package org.babyfish.jimmer.sql.event.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.util.HashSet

open class EvictContext {

    private val items = HashSet<EvictItem>()

    private val disabledAssociations = HashSet<ImmutableProp>()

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
        val opposite = prop.opposite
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
            if (other == null || javaClass != other.javaClass) return false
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

        private val LOCAL = ThreadLocal<EvictContext>()

        @JvmStatic
        fun execute(block: Runnable) {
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

        @JvmStatic
        fun get(): EvictContext? =
            LOCAL.get()
    }
}
