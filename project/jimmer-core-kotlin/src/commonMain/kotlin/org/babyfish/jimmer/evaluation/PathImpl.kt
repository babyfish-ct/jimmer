package org.babyfish.jimmer.evaluation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.runtime.ImmutableSpi

internal open class PathImpl(
    parent: Any,
    override val source: ImmutableSpi,
    override val prop: ImmutableProp,
    override val index: Int,
    override val isLoaded: Boolean,
    override val value: Any?
) : Path {

    private val root: Root<*>

    private val parentImpl: PathImpl?

    private var str: String? = null

    init {
        if (parent is Root<*>) {
            root = parent
            parentImpl = null
        } else {
            val parentCtx = parent as PathImpl
            root = parentCtx.root
            parentImpl = parentCtx
        }
    }

    override val parent: Path?
        get() = parentImpl

    override fun toString(): String {
        var s = str
        if (s == null) {
            val builder = StringBuilder()
            toString("<root>", builder)
            s = builder.toString()
            str = s
        }
        return s
    }

    open fun toString(rootName: String?): String {
        if (rootName == null || rootName.isEmpty()) {
            return toString()
        }
        val builder = StringBuilder()
        toString(rootName, builder)
        return builder.toString()
    }

    private fun toString(rootName: String, builder: StringBuilder) {
        val p = parentImpl
        if (p != null) {
            p.toString(rootName, builder)
        } else {
            builder.append(rootName)
        }
        if (index != -1) {
            if (prop.category == ImmutablePropCategory.REFERENCE_LIST) {
                builder.append('[').append(index).append(']')
            }
        } else {
            builder.append('.').append(prop.name)
        }
    }
}
