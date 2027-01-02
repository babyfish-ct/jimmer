package org.babyfish.jimmer

/**
 * This data structure is cheaper than [Page]
 * because it does not fetch row total count.
 *
 * @param T The row type
 *
 * @see Page
 */
open class Slice<T>(
    open val rows: List<T>,
    open val isHead: Boolean,
    open val isTail: Boolean
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        other as Slice<*>
        if (isHead != other.isHead) return false
        if (isTail != other.isTail) return false
        return rows == other.rows
    }

    override fun hashCode(): Int {
        var result = rows.hashCode()
        result = 31 * result + if (isHead) 1 else 0
        result = 31 * result + if (isTail) 1 else 0
        return result
    }

    override fun toString(): String =
        "Slice{rows=$rows, isHead=$isHead, isTail=$isTail}"
}
