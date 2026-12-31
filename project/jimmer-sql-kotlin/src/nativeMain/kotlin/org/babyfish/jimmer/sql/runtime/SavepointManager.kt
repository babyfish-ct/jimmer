package org.babyfish.jimmer.sql.runtime

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbSavepoint
import org.babyfish.jimmer.sql.exception.ExecutionException

class SavepointManager private constructor() {

    companion object {

        @JvmStatic
        fun setIfNeeded(con: DbConnection, sqlClient: SqlClientImplementor): DbSavepoint? {
            if (con.getAutoCommit()) {
                return null
            }
            return try {
                con.setSavepoint()
            } catch (ex: Exception) {
                throw ExecutionException("Failed to set savepoint", ex)
            }
        }

        @JvmStatic
        fun rollback(con: DbConnection, savepoint: DbSavepoint?) {
            if (savepoint == null) return
            try {
                con.rollback(savepoint)
            } catch (ex: Exception) {
                throw ExecutionException("Failed to rollback to savepoint", ex)
            }
        }

        @JvmStatic
        fun release(con: DbConnection, savepoint: DbSavepoint?) {
            if (savepoint == null) return
            try {
                con.releaseSavepoint(savepoint)
            } catch (ex: Exception) {
                throw ExecutionException("Failed to release savepoint", ex)
            }
        }
    }
}
