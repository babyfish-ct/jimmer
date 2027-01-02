package org.babyfish.jimmer.sql.ast.impl.util

class SqlOptionValidator private constructor() {

    companion object {
        fun validateLocalFetchSize(fetchSize: Int?) {
            if (fetchSize != null && fetchSize < 0) {
                throw IllegalArgumentException("`jdbcFetchSize` cannot be negative")
            }
        }
        fun validateDefaultFetchSize(fetchSize: Int?) {
            if (fetchSize != null && fetchSize <= 0) {
                throw IllegalArgumentException("`defaultJdbcFetchSize` must be greater than 0")
            }
        }
        fun validateLocalQueryTimeout(queryTimeout: Int?) {
            if (queryTimeout != null && queryTimeout < 0) {
                throw IllegalArgumentException("`jdbcQueryTimeout` cannot be negative")
            }
        }
        fun validateDefaultQueryTimeout(queryTimeout: Int?) {
            if (queryTimeout != null && queryTimeout <= 0) {
                throw IllegalArgumentException("`defaultJdbcQueryTimeout` must be greater than 0")
            }
        }
    }
}
