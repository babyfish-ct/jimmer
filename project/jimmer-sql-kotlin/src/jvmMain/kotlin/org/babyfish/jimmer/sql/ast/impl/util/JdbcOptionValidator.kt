package org.babyfish.jimmer.sql.ast.impl.util

class JdbcOptionValidator private constructor() {

    companion object {

        @JvmStatic
        fun validateLocalFetchSize(fetchSize: Int?) {
            if (fetchSize != null && fetchSize < 0) {
                throw IllegalArgumentException("`jdbcFetchSize` cannot be negative")
            }
        }

        @JvmStatic
        fun validateDefaultFetchSize(fetchSize: Int?) {
            if (fetchSize != null && fetchSize <= 0) {
                throw IllegalArgumentException("`defaultJdbcFetchSize` must be greater than 0")
            }
        }

        @JvmStatic
        fun validateLocalQueryTimeout(queryTimeout: Int?) {
            if (queryTimeout != null && queryTimeout < 0) {
                throw IllegalArgumentException("`jdbcQueryTimeout` cannot be negative")
            }
        }

        @JvmStatic
        fun validateDefaultQueryTimeout(queryTimeout: Int?) {
            if (queryTimeout != null && queryTimeout <= 0) {
                throw IllegalArgumentException("`defaultJdbcQueryTimeout` must be greater than 0")
            }
        }
    }
}
