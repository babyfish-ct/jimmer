package org.babyfish.jimmer.sql.ast


import org.babyfish.jimmer.sql.runtime.SqlConnection
interface Executable<R> {

    /**
     * Executed on a JDBC connection determined by jimmer-sql.
     * @return Execution result
     */
    fun execute(): R = execute(null)

    /**
     * Execute on the specified JDBC connection.
     *
     * @return Execution result
     */
    fun execute(con: SqlConnection?): R
}
