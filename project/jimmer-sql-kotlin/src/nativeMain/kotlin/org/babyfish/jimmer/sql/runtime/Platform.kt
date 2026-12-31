package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.db.DbConnection

actual typealias SqlConnection = DbConnection
actual interface SqlPreparedStatement
actual class SqlException : Exception()
