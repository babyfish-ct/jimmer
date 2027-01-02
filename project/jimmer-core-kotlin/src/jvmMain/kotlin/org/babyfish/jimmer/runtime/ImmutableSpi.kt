package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId

actual interface ImmutableSpi {

    actual fun __isLoaded(prop: PropId): Boolean

    actual fun __isLoaded(prop: String): Boolean

    actual fun __isVisible(prop: PropId): Boolean

    actual fun __isVisible(prop: String): Boolean

    actual fun __get(prop: PropId): Any?

    actual fun __get(prop: String): Any?

    actual fun __hashCode(shallow: Boolean): Int

    actual fun __equals(obj: Any?, shallow: Boolean): Boolean

    actual fun __type(): ImmutableType

    actual companion object {

        @JvmStatic
        actual fun equals(a: Any?, b: Any?, shallow: Boolean): Boolean =
            if (a != null) (a as ImmutableSpi).__equals(b, shallow) else b == null
    }
}
