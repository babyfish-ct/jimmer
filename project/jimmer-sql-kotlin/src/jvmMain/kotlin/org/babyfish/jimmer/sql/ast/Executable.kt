package org.babyfish.jimmer.sql.ast

import java.sql.Connection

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
    fun execute(con: Connection?): R
}
