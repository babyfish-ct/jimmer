package org.babyfish.jimmer.sql.filter.impl

import org.babyfish.jimmer.meta.ImmutableType

/**
 * Only used by jimmer internally
 */
interface FilterWrapper {

    val immutableType: ImmutableType

    val filterType: Class<*>

    fun unwrap(): Any? = null

    companion object {

        @JvmStatic
        fun unwrap(filter: Any?): Any? {
            var current = filter
            while (current is FilterWrapper) {
                val unwrappedFilter = current.unwrap() ?: return current
                current = unwrappedFilter
            }
            return current
        }
    }
}
