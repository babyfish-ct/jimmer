package org.babyfish.jimmer.sql.runtime

import java.util.Objects

class JdbcOptions private constructor(
    val fetchSize: Int?,
    val queryTimeout: Int?
) {

    fun fetchSize(fetchSize: Int?): JdbcOptions = of(fetchSize, queryTimeout)

    fun queryTimeout(queryTimeout: Int?): JdbcOptions = of(fetchSize, queryTimeout)

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is JdbcOptions) {
            return false
        }
        return fetchSize == other.fetchSize &&
            queryTimeout == other.queryTimeout
    }

    override fun hashCode(): Int = Objects.hash(fetchSize, queryTimeout)

    companion object {

        @JvmField
        val EMPTY: JdbcOptions = JdbcOptions(null, null)

        @JvmStatic
        fun of(fetchSize: Int?, queryTimeout: Int?): JdbcOptions {
            if (fetchSize == null && queryTimeout == null) {
                return EMPTY
            }
            return JdbcOptions(fetchSize, queryTimeout)
        }
    }
}
