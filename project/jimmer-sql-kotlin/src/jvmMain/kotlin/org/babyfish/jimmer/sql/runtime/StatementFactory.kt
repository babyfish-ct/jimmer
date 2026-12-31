package org.babyfish.jimmer.sql.runtime

import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException

fun interface StatementFactory {

    @Throws(SQLException::class)
    fun preparedStatement(
        con: Connection,
        sql: String,
    ): PreparedStatement
}
