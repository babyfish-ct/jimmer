package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.compat.PlatformObjects

actual class SqlOptions private constructor(
    actual val fetchSize: Int?,
    actual val queryTimeout: Int?
) {

    actual fun fetchSize(fetchSize: Int?): SqlOptions = of(fetchSize, queryTimeout)

    actual fun queryTimeout(queryTimeout: Int?): SqlOptions = of(fetchSize, queryTimeout)

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is SqlOptions) {
            return false
        }
        return fetchSize == other.fetchSize &&
            queryTimeout == other.queryTimeout
    }

    override fun hashCode(): Int = PlatformObjects.hash(fetchSize, queryTimeout)

    actual companion object {

        @JvmField
        actual val EMPTY: SqlOptions = SqlOptions(null, null)

        @JvmStatic
        actual fun of(fetchSize: Int?, queryTimeout: Int?): SqlOptions {
            if (fetchSize == null && queryTimeout == null) {
                return EMPTY
            }
            return SqlOptions(fetchSize, queryTimeout)
        }
    }
}
