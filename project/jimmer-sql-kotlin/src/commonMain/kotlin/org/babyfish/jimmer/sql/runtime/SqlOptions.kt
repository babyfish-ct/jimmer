package org.babyfish.jimmer.sql.runtime

expect class SqlOptions {

    val fetchSize: Int?

    val queryTimeout: Int?

    fun fetchSize(fetchSize: Int?): SqlOptions

    fun queryTimeout(queryTimeout: Int?): SqlOptions

    companion object {
        val EMPTY: SqlOptions

        fun of(fetchSize: Int?, queryTimeout: Int?): SqlOptions
    }
}
