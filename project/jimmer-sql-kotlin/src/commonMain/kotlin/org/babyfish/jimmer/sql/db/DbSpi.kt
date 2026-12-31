package org.babyfish.jimmer.sql.db

interface DbCloseable {
    fun close()
}

enum class DbType {
    BOOLEAN,
    BYTE,
    SHORT,
    INT,
    LONG,
    FLOAT,
    DOUBLE,
    DECIMAL,
    STRING,
    BYTES,
    DATE,
    TIME,
    TIMESTAMP,
    DATE_TIME,
    OFFSET_TIME,
    OFFSET_DATE_TIME,
    ZONED_DATE_TIME,
    UUID,
    JSON,
    OTHER
}

open class DbException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

class DbTimeoutException(
    message: String,
    cause: Throwable? = null
) : DbException(message, cause)

class DbValueException(
    message: String,
    cause: Throwable? = null
) : DbException(message, cause)

interface DbSavepoint

interface DbConnection : DbCloseable {
    fun createStatement(): DbStatement
    fun prepareStatement(sql: String, generatedKeys: Boolean = false): DbPreparedStatement
    fun commit()
    fun rollback()
    fun setAutoCommit(autoCommit: Boolean)
    fun getAutoCommit(): Boolean
    fun isClosed(): Boolean
    fun setSavepoint(): DbSavepoint? =
        throw UnsupportedOperationException("Savepoints are not supported by this connection")
    fun rollback(savepoint: DbSavepoint): Unit =
        throw UnsupportedOperationException("Savepoints are not supported by this connection")
    fun releaseSavepoint(savepoint: DbSavepoint): Unit =
        throw UnsupportedOperationException("Savepoints are not supported by this connection")
    override fun close()
}

interface DbStatement : DbCloseable {
    fun execute(sql: String): Boolean
    fun executeUpdate(sql: String): Int
    fun setFetchSize(fetchSize: Int) {}
    override fun close()
}

interface DbPreparedStatement : DbStatement {
    fun bind(index: Int, value: Any?, type: DbType? = null)
    fun addBatch()
    fun clearParameters()
    fun executeQuery(): DbResultSet
    fun executeUpdate(): Int
    fun executeBatch(): List<Int>
    fun getGeneratedKeys(): DbResultSet
    override fun close()
}

interface DbResultSet : DbCloseable {
    fun next(): Boolean
    fun get(index: Int): Any?
    fun get(name: String): Any?
    fun wasNull(): Boolean
    fun getMetaData(): DbResultSetMetaData
    override fun close()
}

interface DbResultSetMetaData {
    fun getColumnCount(): Int
    fun getColumnLabel(index: Int): String
    fun getColumnType(index: Int): DbType
}

data class SqlParameter(
    val index: Int,
    val value: Any?,
    val type: DbType? = null
)

data class SqlCommand(
    val sql: String,
    val parameters: List<SqlParameter> = emptyList(),
    val batchParameters: List<List<SqlParameter>> = emptyList()
)

interface DbExecutor {
    fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T?

    fun executeUpdate(
        connection: DbConnection,
        command: SqlCommand
    ): Int

    /**
     * Stream all result rows into [consumer] and return the number of rows.
     * Implementations must close result-set and statement resources.
     */
    fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int

    fun executeBatch(
        connection: DbConnection,
        command: SqlCommand
    ): List<Int> = listOf(executeUpdate(connection, command))
}

fun interface DbConnectionProvider {
    fun openConnection(): DbConnection
}

interface DbTransaction : DbCloseable {
    val connection: DbConnection
    fun commit()
    fun rollback()
    override fun close()
}

interface DbValueReader {
    fun read(resultSet: DbResultSet, index: Int, type: DbType?): Any?
    fun read(resultSet: DbResultSet, name: String, type: DbType?): Any?
}

interface DbValueWriter {
    fun write(statement: DbPreparedStatement, index: Int, value: Any?, type: DbType?)
}

/**
 * Thread-local stack of active database connections. It lets marshalling code
 * opt into a connection without coupling to any concrete database driver.
 */
class DbConnectionContext private constructor(
    private val parent: DbConnectionContext?,
    val connection: DbConnection
) {
    companion object {
        private val LOCAL = org.babyfish.jimmer.sql.compat.PlatformThreadLocal<DbConnectionContext?>()

        fun push(connection: DbConnection): DbConnectionContext {
            val context = DbConnectionContext(LOCAL.get(), connection)
            LOCAL.set(context)
            return context
        }

        fun pop(context: DbConnectionContext) {
            val current = LOCAL.get()
            if (current !== context) {
                throw IllegalStateException("The database connection context is not the current context")
            }
            LOCAL.set(context.parent)
        }

        fun peek(): DbConnectionContext? = LOCAL.get()

        fun currentConnection(): DbConnection? = LOCAL.get()?.connection
    }
}
