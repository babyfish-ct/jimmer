package org.babyfish.jimmer.sql.association

import java.util.Objects

open class Association<S, T>(
    private val source: S,
    private val target: T
) {

    open fun source(): S = source

    open fun target(): T = target

    override fun hashCode(): Int = Objects.hash(source, target)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as Association<*, *>
        return Objects.equals(source, other.source) && Objects.equals(target, other.target)
    }

    override fun toString(): String =
        "Association{source=$source, target=$target}"
}
