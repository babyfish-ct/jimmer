package org.babyfish.jimmer.sql.db

/**
 * Database-independent transaction boundary. Implementations obtain a connection
 * from [DbConnectionProvider] and run the caller's block inside commit/rollback rules.
 */
interface DbTransactionManager {
    fun <T> execute(block: (DbConnection) -> T): T
    fun <T> executeReadOnly(block: (DbConnection) -> T): T = execute(block)
}

open class SimpleDbTransactionManager(
    private val provider: DbConnectionProvider
) : DbTransactionManager {

    override fun <T> execute(block: (DbConnection) -> T): T {
        val connection = provider.openConnection()
        var autoCommit = false
        try {
            autoCommit = connection.getAutoCommit()
            if (autoCommit) {
                connection.setAutoCommit(false)
            }
            val result = block(connection)
            connection.commit()
            return result
        } catch (ex: Throwable) {
            try {
                connection.rollback()
            } catch (_: Throwable) {
                // Preserve the original failure.
            }
            throw ex
        } finally {
            try {
                if (autoCommit) {
                    connection.setAutoCommit(true)
                }
            } catch (_: Throwable) {
                // Preserve the original failure.
            }
            try {
                connection.close()
            } catch (_: Throwable) {
                // Preserve the original failure.
            }
        }
    }
}
