package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.exception.ExecutionException
import java.sql.Connection
import java.sql.SQLException
import java.sql.Savepoint

class SavepointManager private constructor() {

    fun interface ConnectionSupplier {

        @Throws(SQLException::class)
        fun get(): Connection
    }

    companion object {

        @JvmStatic
        fun setIfNeeded(con: Connection, sqlClient: JSqlClientImplementor): Savepoint? {
            if (sqlClient.dialect.isTransactionAbortedByError()) {
                return try {
                    if (con.autoCommit) null else con.setSavepoint()
                } catch (ex: SQLException) {
                    throw ExecutionException("Failed to set savepoint", ex)
                }
            }
            return null
        }

        @JvmStatic
        fun rollback(con: ConnectionSupplier, savepoint: Savepoint?) {
            if (savepoint != null) {
                try {
                    con.get().rollback(savepoint)
                } catch (e: SQLException) {
                    throw ExecutionException("Failed to rollback to savepoint", e)
                }
            }
        }

        @JvmStatic
        fun release(con: ConnectionSupplier, savepoint: Savepoint?) {
            if (savepoint != null) {
                try {
                    con.get().releaseSavepoint(savepoint)
                } catch (e: SQLException) {
                    throw ExecutionException("Failed to release savepoint", e)
                }
            }
        }
    }
}
