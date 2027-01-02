package org.babyfish.jimmer

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi

actual object DraftObjects {

    actual fun set(draft: Any?, prop: PropId, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    actual fun set(draft: Any?, prop: String, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    actual fun set(draft: Any?, prop: ImmutableProp, value: Any?) {
        (draft as DraftSpi).__set(prop.id, value)
    }

    actual fun set(draft: Any?, prop: TypedProp<*, *>, value: Any?) {
        (draft as DraftSpi).__set(prop.unwrap().id, value)
    }

    actual fun unload(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__unload(prop)
    }

    actual fun unload(draft: Any?, prop: String) {
        (draft as DraftSpi).__unload(prop)
    }

    actual fun unload(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__unload(prop.id)
    }

    actual fun unload(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__unload(prop.unwrap().id)
    }

    actual fun show(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, true)
    }

    actual fun show(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, true)
    }

    actual fun show(draft: Any?, prop: ImmutableProp) {
        show(draft, prop.id)
    }

    actual fun show(draft: Any?, prop: TypedProp<*, *>) {
        show(draft, prop.unwrap().id)
    }

    actual fun hide(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, false)
    }

    actual fun hide(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, false)
    }

    actual fun hide(draft: Any?, prop: ImmutableProp) {
        hide(draft, prop.id)
    }

    actual fun hide(draft: Any?, prop: TypedProp<*, *>) {
        hide(draft, prop.unwrap().id)
    }
}
