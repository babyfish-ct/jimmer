package org.babyfish.jimmer.sql.filter.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.compat.PlatformClass

/**
 * Only used by jimmer internally
 */
interface FilterWrapper {

    val immutableType: ImmutableType

    val filterType: PlatformClass<*>

    fun unwrap(): Any? = null

    companion object {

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
