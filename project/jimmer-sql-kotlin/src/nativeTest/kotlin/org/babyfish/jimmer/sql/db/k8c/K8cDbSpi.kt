@file:OptIn(kotlin.time.ExperimentalTime::class, kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.db.k8c

import cn.enaium.k8c.api.ColumnMetadata
import cn.enaium.k8c.api.Connection
import cn.enaium.k8c.api.ConnectionFactory
import cn.enaium.k8c.api.DataConversionException
import cn.enaium.k8c.api.Decimal
import cn.enaium.k8c.api.JdbcException
import cn.enaium.k8c.api.Row
import cn.enaium.k8c.api.SqlType
import cn.enaium.k8c.api.TimeoutException as K8cTimeoutException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbException
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbResultSetMetaData
import org.babyfish.jimmer.sql.db.DbSavepoint
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.db.DbTimeoutException
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.DbValueException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * [DbConnectionProvider] backed by `cn.enaium.k8c`.
 *
 * The provider only depends on the generic k8c SPI. Driver registration and database-specific
 * SQL/binding adaptations are supplied by separate support files, so this adapter stays neutral.
 *
 * The synchronous Jimmer SPI methods bridge to k8c's coroutine API. A connection serializes
 * statements internally, matching Jimmer's single-threaded connection contract.
 */
class K8cConnectionProvider private constructor(
    private val factory: ConnectionFactory,
    private val adapter: K8cAdapter
) : DbConnectionProvider {

    constructor(url: String) : this(createK8cConnectionFactory(url))

    constructor(factory: ConnectionFactory) : this(factory, k8cAdapterFor(factory))

    override fun openConnection(): DbConnection =
        K8cDbConnection(
            k8cSync { factory.create() },
            adapter
        )

    companion object {
        fun fromUrl(url: String): K8cConnectionProvider = K8cConnectionProvider(url)

        fun fromFactory(factory: ConnectionFactory): K8cConnectionProvider =
            K8cConnectionProvider(factory)
    }
}

fun k8cConnectionProvider(url: String): K8cConnectionProvider = K8cConnectionProvider(url)

fun k8cConnectionProvider(factory: ConnectionFactory): K8cConnectionProvider =
    K8cConnectionProvider(factory)

private inline fun <T> k8cSync(crossinline block: suspend () -> T): T =
    try {
        runBlocking { block() }
    } catch (e: DbException) {
        throw e
    } catch (e: K8cTimeoutException) {
        throw DbTimeoutException(e.message ?: "Database operation timed out", e)
    } catch (e: DataConversionException) {
        throw DbValueException(e.message ?: "Database value conversion failed", e)
    } catch (e: JdbcException) {
        throw DbException(e.message ?: e::class.simpleName ?: "Database error", e)
    } catch (e: Throwable) {
        throw DbException(e.message ?: e::class.simpleName ?: "Database error", e)
    }

private class K8cSavepoint(val name: String) : DbSavepoint {
    override fun toString(): String = name
}

private data class K8cBinding(
    val index: Int,
    val value: Any?,
    val type: DbType?
)

private data class K8cColumn(
    val name: String,
    val type: DbType
)

private data class K8cMaterializedResult(
    val columns: List<K8cColumn>,
    val rows: List<List<Any?>>,
    val rowsUpdated: Long
)

private class K8cDbConnection(
    private val connection: Connection,
    internal val adapter: K8cAdapter
) : DbConnection {

    private var autoCommit: Boolean = true
    private var transactionActive: Boolean = false
    private var closed: Boolean = false
    private var counter: Int = 0

    private fun ensureOpen() {
        if (closed) throw DbException("Connection is closed")
    }

    private fun beginIfNeeded() {
        if (!autoCommit && !transactionActive) {
            k8cSync { connection.beginTransaction() }
            transactionActive = true
        }
    }

    override fun createStatement(): DbStatement = K8cDbStatement(this)

    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement =
        K8cDbPreparedStatement(this, sql, generatedKeys)

    override fun commit() {
        ensureOpen()
        if (transactionActive) {
            k8cSync { connection.commitTransaction() }
            transactionActive = false
        }
    }

    override fun rollback() {
        ensureOpen()
        if (transactionActive) {
            k8cSync { connection.rollbackTransaction() }
            transactionActive = false
        }
    }

    override fun setAutoCommit(autoCommit: Boolean) {
        ensureOpen()
        if (this.autoCommit == autoCommit) return
        if (autoCommit) {
            if (transactionActive) {
                k8cSync { connection.commitTransaction() }
                transactionActive = false
            }
            k8cSync { connection.setAutoCommit(true) }
            this.autoCommit = true
        } else {
            k8cSync { connection.setAutoCommit(false) }
            this.autoCommit = false
        }
    }

    override fun getAutoCommit(): Boolean = autoCommit

    override fun isClosed(): Boolean = closed

    override fun setSavepoint(): DbSavepoint {
        ensureOpen()
        beginIfNeeded()
        if (autoCommit) {
            throw DbException("Savepoints are only supported inside a transaction")
        }
        val name = "jimmer_sp_${++counter}"
        k8cSync { connection.createSavepoint(name) }
        return K8cSavepoint(name)
    }

    override fun rollback(savepoint: DbSavepoint) {
        ensureOpen()
        if (!transactionActive) return
        val name = (savepoint as? K8cSavepoint)?.name
            ?: throw DbException("Unsupported savepoint: $savepoint")
        k8cSync { connection.rollbackToSavepoint(name) }
    }

    override fun releaseSavepoint(savepoint: DbSavepoint) {
        ensureOpen()
        if (!transactionActive) return
        val name = (savepoint as? K8cSavepoint)?.name
            ?: throw DbException("Unsupported savepoint: $savepoint")
        k8cSync { connection.releaseSavepoint(name) }
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            k8cSync { connection.close() }
        } catch (_: Throwable) {
        }
    }

    internal fun execute(
        sql: String,
        bindings: Collection<K8cBinding>,
        generatedKeys: Boolean,
        fetchSize: Int? = null
    ): List<K8cMaterializedResult> {
        ensureOpen()
        beginIfNeeded()
        val effectiveSql = adapter.rewriteSql(sql)
        return k8cSync {
            val statement = connection.createStatement(effectiveSql)
            run {
                for (binding in bindings) {
                    val index = binding.index
                    val (value, sqlType) = toK8cBinding(binding, adapter)
                    if (value == null) {
                        if (sqlType != null) {
                            statement.bindNull(index, sqlType)
                        } else {
                            statement.bind(index, null)
                        }
                    } else if (sqlType != null) {
                        statement.bind(index, value, sqlType)
                    } else {
                        statement.bind(index, value)
                    }
                }
                if (generatedKeys) {
                    statement.returnGeneratedValues("*")
                }
                if (fetchSize != null && fetchSize > 0) {
                    statement.fetchSize(fetchSize)
                }
                val results = ArrayList<K8cMaterializedResult>()
                statement.execute().collect { result ->
                    val metadata = result.getRowMetadata()
                    val columns = metadata?.columns?.map { it.toK8cColumn() } ?: emptyList()
                    val updated = adapter.normalizeAffectedRowCount(
                        effectiveSql,
                        result.rowsUpdated
                    )
                    if (metadata != null) {
                        val rows = ArrayList<List<Any?>>()
                        val width = metadata.columns.size
                        result.rows.collect { row ->
                            rows.add(snapshotRow(row, width))
                        }
                        results.add(K8cMaterializedResult(columns, rows, updated))
                    } else {
                        val rows = ArrayList<List<Any?>>()
                        result.rows.collect { row ->
                            rows.add(snapshotRow(row, 0))
                        }
                        results.add(K8cMaterializedResult(emptyList(), rows, updated))
                    }
                }
                results
            }
        }
    }

    private fun snapshotRow(row: Row, width: Int): List<Any?> =
        if (width > 0) {
            List(width) { index -> row.get(index) }
        } else {
            emptyList()
        }
}

private class K8cDbStatement(
    private val owner: K8cDbConnection
) : DbStatement {

    private var closed = false

    override fun execute(sql: String): Boolean {
        checkOpen()
        val results = owner.execute(sql, emptyList(), false)
        return results.any { it.columns.isNotEmpty() || it.rows.isNotEmpty() }
    }

    override fun executeUpdate(sql: String): Int {
        checkOpen()
        val results = owner.execute(sql, emptyList(), false)
        return results.sumOf { it.rowsUpdated }.toInt()
    }

    override fun close() {
        closed = true
    }

    private fun checkOpen() {
        if (closed) throw DbException("Statement is closed")
    }
}

private class K8cDbPreparedStatement(
    private val owner: K8cDbConnection,
    private val sql: String,
    private val generatedKeys: Boolean
) : DbPreparedStatement {

    private val effectiveSql: String = owner.adapter.rewriteSql(sql)

    private val bindings = LinkedHashMap<Int, K8cBinding>()
    private val batch = ArrayList<List<K8cBinding>>()
    private var closed = false
    private var fetchSize: Int? = null
    private var lastResults: List<K8cMaterializedResult> = emptyList()

    override fun bind(index: Int, value: Any?, type: DbType?) {
        checkOpen()
        bindings[index - 1] = K8cBinding(index - 1, value, type)
    }

    override fun addBatch() {
        checkOpen()
        batch.add(bindings.values.toList())
    }

    override fun clearParameters() {
        checkOpen()
        bindings.clear()
    }

    override fun setFetchSize(fetchSize: Int) {
        checkOpen()
        this.fetchSize = fetchSize
    }

    override fun execute(sql: String): Boolean {
        checkOpen()
        val results = owner.execute(sql, emptyList(), false)
        return results.any { it.columns.isNotEmpty() || it.rows.isNotEmpty() }
    }

    override fun executeUpdate(sql: String): Int {
        checkOpen()
        val results = owner.execute(sql, emptyList(), false)
        return results.sumOf { it.rowsUpdated }.toInt()
    }

    override fun executeQuery(): DbResultSet {
        checkOpen()
        val results = owner.execute(effectiveSql, bindings.values, generatedKeys, fetchSize)
        lastResults = results
        val result = results.firstOrNull { it.columns.isNotEmpty() }
            ?: results.firstOrNull()
            ?: K8cMaterializedResult(emptyList(), emptyList(), 0)
        return K8cResultSet(result.columns, result.rows)
    }

    override fun executeUpdate(): Int {
        checkOpen()
        val results = owner.execute(effectiveSql, bindings.values, generatedKeys, fetchSize)
        lastResults = results
        return results.sumOf { it.rowsUpdated }.toInt()
    }

    override fun executeBatch(): List<Int> {
        checkOpen()
        if (batch.isEmpty()) {
            return listOf(executeUpdate())
        }
        val all = batch.map { snapshot ->
            owner.execute(effectiveSql, snapshot, generatedKeys, fetchSize)
        }
        lastResults = all.flatten()
        return all.map { results ->
            val count = results.sumOf { it.rowsUpdated }.toInt()
            count
        }
    }

    override fun getGeneratedKeys(): DbResultSet {
        checkOpen()
        val generated = lastResults.firstOrNull { it.columns.isNotEmpty() }
            ?: lastResults.firstOrNull { it.rows.isNotEmpty() }
            ?: K8cMaterializedResult(emptyList(), emptyList(), 0)
        return K8cResultSet(generated.columns, generated.rows)
    }

    override fun close() {
        closed = true
    }

    private fun checkOpen() {
        if (closed) throw DbException("Prepared statement is closed")
    }
}

private class K8cResultSet(
    private val columns: List<K8cColumn>,
    private val rows: List<List<Any?>>
) : DbResultSet {

    private var cursor: Int = -1
    private var closed: Boolean = false
    private var lastWasNull: Boolean = false

    override fun next(): Boolean {
        if (closed) throw DbException("Result set is closed")
        if (cursor + 1 >= rows.size) {
            cursor = rows.size
            return false
        }
        cursor++
        return true
    }

    override fun get(index: Int): Any? {
        checkOpen()
        if (cursor !in rows.indices) {
            throw DbException("Result set cursor is not positioned on a row")
        }
        val row = rows[cursor]
        val value = row.getOrNull(index - 1)
        lastWasNull = value == null
        return value
    }

    override fun get(name: String): Any? {
        checkOpen()
        val index = columns.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        if (index < 0) throw DbValueException("Column '$name' does not exist")
        return get(index + 1)
    }

    override fun wasNull(): Boolean = lastWasNull

    override fun getMetaData(): DbResultSetMetaData = K8cResultSetMetaData(columns)

    override fun close() {
        closed = true
    }

    private fun checkOpen() {
        if (closed) throw DbException("Result set is closed")
    }
}

private class K8cResultSetMetaData(
    private val columns: List<K8cColumn>
) : DbResultSetMetaData {
    override fun getColumnCount(): Int = columns.size

    override fun getColumnLabel(index: Int): String =
        columns.getOrNull(index - 1)?.name ?: "column_$index"

    override fun getColumnType(index: Int): DbType =
        columns.getOrNull(index - 1)?.type ?: DbType.OTHER
}

private fun ColumnMetadata.toK8cColumn(): K8cColumn =
    K8cColumn(name, type.toDbType())


private fun SqlType.toDbType(): DbType = when (this) {
    SqlType.BOOLEAN -> DbType.BOOLEAN
    SqlType.SMALLINT -> DbType.SHORT
    SqlType.INTEGER -> DbType.INT
    SqlType.BIGINT -> DbType.LONG
    SqlType.REAL, SqlType.DOUBLE -> DbType.DOUBLE
    SqlType.DECIMAL -> DbType.DECIMAL
    SqlType.CHAR, SqlType.VARCHAR -> DbType.STRING
    SqlType.BINARY -> DbType.BYTES
    SqlType.DATE -> DbType.DATE
    SqlType.TIME -> DbType.TIME
    SqlType.TIMESTAMP -> DbType.TIMESTAMP
    SqlType.TIMESTAMP_WITH_TIME_ZONE -> DbType.OFFSET_DATE_TIME
    SqlType.UUID -> DbType.UUID
    SqlType.JSON, SqlType.JSONB -> DbType.JSON
    else -> DbType.OTHER
}

private fun DbType.toK8cSqlType(): SqlType? = when (this) {
    DbType.BOOLEAN -> SqlType.BOOLEAN
    DbType.BYTE, DbType.SHORT -> SqlType.SMALLINT
    DbType.INT -> SqlType.INTEGER
    DbType.LONG -> SqlType.BIGINT
    DbType.FLOAT, DbType.DOUBLE -> SqlType.DOUBLE
    DbType.DECIMAL -> SqlType.DECIMAL
    DbType.STRING -> SqlType.VARCHAR
    DbType.BYTES -> SqlType.BINARY
    DbType.DATE -> SqlType.DATE
    DbType.TIME -> SqlType.TIME
    DbType.TIMESTAMP, DbType.DATE_TIME -> SqlType.TIMESTAMP
    DbType.OFFSET_TIME -> SqlType.TIME
    DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> SqlType.TIMESTAMP_WITH_TIME_ZONE
    DbType.UUID -> SqlType.UUID
    DbType.JSON -> SqlType.JSON
    DbType.OTHER -> null
}

private fun toK8cBindValue(value: Any?): Any? = when (value) {
    null -> null
    is PlatformDate -> Instant.fromEpochMilliseconds(value.getTime())
    is Enum<*> -> value.name
    is Char -> value.toString()
    is Decimal -> value
    is List<*> -> value.joinToString(",")
    else -> value
}

private fun toK8cBinding(binding: K8cBinding, adapter: K8cAdapter): Pair<Any?, SqlType?> {
    val value = toK8cBindValue(binding.value)
    val sqlType = binding.type?.toK8cSqlType() ?: inferK8cSqlType(value)
    return adapter.adaptBinding(value, sqlType)
}

private fun inferK8cSqlType(value: Any?): SqlType? = when (value) {
    null -> null
    is Boolean -> SqlType.BOOLEAN
    is Byte, is Short -> SqlType.SMALLINT
    is Int -> SqlType.INTEGER
    is Long -> SqlType.BIGINT
    is Float, is Double -> SqlType.DOUBLE
    is Decimal -> SqlType.DECIMAL
    is String, is Char, is Enum<*> -> SqlType.VARCHAR
    is ByteArray -> SqlType.BINARY
    is Uuid -> SqlType.UUID
    is LocalDate -> SqlType.DATE
    is LocalTime -> SqlType.TIME
    is LocalDateTime -> SqlType.TIMESTAMP
    is Instant -> SqlType.TIMESTAMP_WITH_TIME_ZONE
    else -> null
}


