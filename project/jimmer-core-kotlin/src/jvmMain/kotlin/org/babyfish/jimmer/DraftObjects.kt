package org.babyfish.jimmer

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi

actual object DraftObjects {

    @JvmStatic
    actual fun set(draft: Any?, prop: PropId, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    @JvmStatic
    actual fun set(draft: Any?, prop: String, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    @JvmStatic
    actual fun set(draft: Any?, prop: ImmutableProp, value: Any?) {
        (draft as DraftSpi).__set(prop.id, value)
    }

    @JvmStatic
    actual fun set(draft: Any?, prop: TypedProp<*, *>, value: Any?) {
        (draft as DraftSpi).__set(prop.unwrap().id, value)
    }

    @JvmStatic
    actual fun unload(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__unload(prop)
    }

    @JvmStatic
    actual fun unload(draft: Any?, prop: String) {
        (draft as DraftSpi).__unload(prop)
    }

    @JvmStatic
    actual fun unload(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__unload(prop.id)
    }

    @JvmStatic
    actual fun unload(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__unload(prop.unwrap().id)
    }

    @JvmStatic
    actual fun show(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, true)
    }

    @JvmStatic
    actual fun show(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, true)
    }

    @JvmStatic
    actual fun show(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__show(prop.id, true)
    }

    @JvmStatic
    actual fun show(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__show(prop.unwrap().id, true)
    }

    @JvmStatic
    actual fun hide(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, false)
    }

    @JvmStatic
    actual fun hide(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, false)
    }

    @JvmStatic
    actual fun hide(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__show(prop.id, false)
    }

    @JvmStatic
    actual fun hide(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__show(prop.unwrap().id, false)
    }
}
