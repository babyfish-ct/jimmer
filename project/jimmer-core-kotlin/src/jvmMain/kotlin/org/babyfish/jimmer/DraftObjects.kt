package org.babyfish.jimmer

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi

object DraftObjects {

    @JvmStatic
    fun set(draft: Any?, prop: PropId, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    @JvmStatic
    fun set(draft: Any?, prop: String, value: Any?) {
        (draft as DraftSpi).__set(prop, value)
    }

    @JvmStatic
    fun set(draft: Any?, prop: ImmutableProp, value: Any?) {
        (draft as DraftSpi).__set(prop.id, value)
    }

    @JvmStatic
    fun set(draft: Any?, prop: TypedProp<*, *>, value: Any?) {
        (draft as DraftSpi).__set(prop.unwrap().id, value)
    }

    @JvmStatic
    fun unload(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__unload(prop)
    }

    @JvmStatic
    fun unload(draft: Any?, prop: String) {
        (draft as DraftSpi).__unload(prop)
    }

    @JvmStatic
    fun unload(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__unload(prop.id)
    }

    @JvmStatic
    fun unload(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__unload(prop.unwrap().id)
    }

    @JvmStatic
    fun show(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, true)
    }

    @JvmStatic
    fun show(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, true)
    }

    @JvmStatic
    fun show(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__show(prop.id, true)
    }

    @JvmStatic
    fun show(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__show(prop.unwrap().id, true)
    }

    @JvmStatic
    fun hide(draft: Any?, prop: PropId) {
        (draft as DraftSpi).__show(prop, false)
    }

    @JvmStatic
    fun hide(draft: Any?, prop: String) {
        (draft as DraftSpi).__show(prop, false)
    }

    @JvmStatic
    fun hide(draft: Any?, prop: ImmutableProp) {
        (draft as DraftSpi).__show(prop.id, false)
    }

    @JvmStatic
    fun hide(draft: Any?, prop: TypedProp<*, *>) {
        (draft as DraftSpi).__show(prop.unwrap().id, false)
    }
}
