package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp

open class FetchPath private constructor(
    val parent: FetchPath?,
    val prop: ImmutableProp
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as FetchPath
        if (parent != other.parent) return false
        return prop == other.prop
    }

    override fun hashCode(): Int {
        var result = if (parent != null) parent.hashCode() else 0
        result = 31 * result + prop.hashCode()
        return result
    }

    override fun toString(): String =
        if (parent != null) {
            "$parent.${prop.name}"
        } else {
            prop.name
        }

    companion object {

        @JvmStatic
        fun of(parent: FetchPath?, prop: ImmutableProp): FetchPath {
            if (parent != null && parent.prop === prop) {
                return parent
            }
            return FetchPath(parent, prop)
        }
    }
}
