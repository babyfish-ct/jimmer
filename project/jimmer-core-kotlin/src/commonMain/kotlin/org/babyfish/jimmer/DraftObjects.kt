package org.babyfish.jimmer

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp

expect object DraftObjects {

    fun set(draft: Any?, prop: PropId, value: Any?)

    fun set(draft: Any?, prop: String, value: Any?)

    fun set(draft: Any?, prop: ImmutableProp, value: Any?)

    fun set(draft: Any?, prop: TypedProp<*, *>, value: Any?)

    fun unload(draft: Any?, prop: PropId)

    fun unload(draft: Any?, prop: String)

    fun unload(draft: Any?, prop: ImmutableProp)

    fun unload(draft: Any?, prop: TypedProp<*, *>)

    fun show(draft: Any?, prop: PropId)

    fun show(draft: Any?, prop: String)

    fun show(draft: Any?, prop: ImmutableProp)

    fun show(draft: Any?, prop: TypedProp<*, *>)

    fun hide(draft: Any?, prop: PropId)

    fun hide(draft: Any?, prop: String)

    fun hide(draft: Any?, prop: ImmutableProp)

    fun hide(draft: Any?, prop: TypedProp<*, *>)
}
