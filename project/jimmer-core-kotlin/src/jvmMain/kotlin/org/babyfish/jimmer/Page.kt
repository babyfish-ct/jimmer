package org.babyfish.jimmer

import java.beans.ConstructorProperties
import java.util.Collections

/**
 * This data structure is more expensive than [Slice]
 * because it fetches row total count.
 *
 * @param T The row type
 *
 * @see Slice
 */
open class Page<T> @ConstructorProperties("rows", "totalRowCount", "totalPageCount") constructor(
    rows: List<@JvmSuppressWildcards T>?,
    open val totalRowCount: Long,
    open val totalPageCount: Long
) {

    open val rows: List<T> =
        if (rows != null && rows.isNotEmpty()) rows else Collections.emptyList()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as Page<*>
        if (totalRowCount != other.totalRowCount) return false
        if (totalPageCount != other.totalPageCount) return false
        return rows == other.rows
    }

    override fun hashCode(): Int {
        var result = rows.hashCode()
        result = 31 * result + (totalRowCount xor (totalRowCount ushr 32)).toInt()
        result = 31 * result + (totalPageCount xor (totalPageCount ushr 32)).toInt()
        return result
    }

    override fun toString(): String =
        "Page{rows=$rows, totalRowCount=$totalRowCount, totalPageCount=$totalPageCount}"
}
