package org.babyfish.jimmer.sql.association

open class Association<S, T>(
    private val source: S,
    private val target: T
) {

    open fun source(): S = source

    open fun target(): T = target

    override fun hashCode(): Int = 31 * (source?.hashCode() ?: 0) + (target?.hashCode() ?: 0)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as Association<*, *>
        return source == other.source && target == other.target
    }

    override fun toString(): String =
        "Association{source=$source, target=$target}"
}
