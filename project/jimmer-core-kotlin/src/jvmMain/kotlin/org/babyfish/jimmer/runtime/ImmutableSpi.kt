package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId

interface ImmutableSpi {

    fun __isLoaded(prop: PropId): Boolean

    fun __isLoaded(prop: String): Boolean

    fun __isVisible(prop: PropId): Boolean

    fun __isVisible(prop: String): Boolean

    fun __get(prop: PropId): Any?

    fun __get(prop: String): Any?

    fun __hashCode(shallow: Boolean): Int

    fun __equals(obj: Any?, shallow: Boolean): Boolean

    fun __type(): ImmutableType

    companion object {

        @JvmStatic
        fun equals(a: Any?, b: Any?, shallow: Boolean): Boolean =
            if (a != null) (a as ImmutableSpi).__equals(b, shallow) else b == null
    }
}
