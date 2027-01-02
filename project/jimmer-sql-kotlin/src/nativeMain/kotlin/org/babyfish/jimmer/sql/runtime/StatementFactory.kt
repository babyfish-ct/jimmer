package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbPreparedStatement

fun interface StatementFactory {

    fun preparedStatement(con: DbConnection, sql: String): DbPreparedStatement
}
