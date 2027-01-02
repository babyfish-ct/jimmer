package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbStatement

/**
 * Minimal [DbConnection] stub for tests that only need a marker connection handle.
 */
internal open class NativeTestDbConnection : DbConnection {

    override fun createStatement(): DbStatement =
        throw UnsupportedOperationException("Stub DbConnection does not support statements")

    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement =
        throw UnsupportedOperationException("Stub DbConnection does not support statements")

    override fun commit() = Unit
    override fun rollback() = Unit
    override fun setAutoCommit(autoCommit: Boolean) = Unit
    override fun getAutoCommit(): Boolean = true
    override fun isClosed(): Boolean = false
    override fun close() = Unit
}
