package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.client.SqlClientConfiguration
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbConnectionContext
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DefaultDbExecutor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.runtime.SqlConnection

internal class NativeRuntime(
    val configuration: SqlClientConfiguration,
    private val runtimeExecutor: org.babyfish.jimmer.sql.runtime.Executor? = null
) {
    var ksqlClient: Any? = null
    var filtersManager: org.babyfish.jimmer.sql.kt.filter.SimpleKFilters? = null
    var triggers: org.babyfish.jimmer.sql.event.Triggers? = null
    fun eventConnection(con: SqlConnection?): SqlConnection? =
        if (triggers?.isTransaction == true) con else null

    private val transientResolvers = mutableMapOf<ImmutableProp, TransientResolver<*, *>>()

    fun transientResolver(prop: ImmutableProp): TransientResolver<*, *>? {
        transientResolvers[prop]?.let { return it }
        val factory = prop.transientResolverFactory ?: return null
        val client = ksqlClient
            ?: throw IllegalStateException("Native SqlClient is not attached to runtime")
        val resolver = factory.invoke(client) as TransientResolver<*, *>
        transientResolvers[prop] = resolver
        return resolver
    }

    val dialectName: String
        get() = configuration.dialect.name

    private val executor: DbExecutor
        get() = runtimeExecutor?.let { RuntimeExecutorAdapter(it) }
            ?: configuration.executor
            ?: DefaultDbExecutor()

    fun <R> useConnection(con: SqlConnection?, block: (DbConnection) -> R): R {
        if (con != null) {
            return block(con)
        }
        DbConnectionContext.currentConnection()?.let {
            return block(it)
        }
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException(
                "No connection is available: configure a DbConnectionProvider on the client or pass an explicit connection"
            )
        val connection = provider.openConnection()
        try {
            return block(connection)
        } finally {
            connection.close()
        }
    }

    val usesDefaultExecutor: Boolean
        get() = runtimeExecutor == null && configuration.executor == null

    fun update(con: SqlConnection?, command: SqlCommand): Int =
        useConnection(con) { connection -> executor.executeUpdate(connection, command) }

    fun updateBatch(con: SqlConnection?, command: SqlCommand): List<Int> =
        useConnection(con) { connection -> executor.executeBatch(connection, command) }

    fun updateWithGeneratedKey(
        con: SqlConnection?,
        command: SqlCommand,
        keyColumn: String? = null
    ): Pair<Int, Any?> =
        useConnection(con) { connection ->
            val statement = connection.prepareStatement(command.sql, true)
            try {
                for (parameter in command.parameters) {
                    statement.bind(parameter.index, parameter.value, parameter.type)
                }
                val count = statement.executeUpdate()
                var key: Any? = null
                val keys = statement.getGeneratedKeys()
                try {
                    if (keys.next()) {
                        var keyIndex = 1
                        if (keyColumn != null) {
                            val metadata = keys.getMetaData()
                            for (index in 1..metadata.getColumnCount()) {
                                if (metadata.getColumnLabel(index).equals(keyColumn, ignoreCase = true)) {
                                    keyIndex = index
                                    break
                                }
                            }
                        }
                        key = keys.get(keyIndex)
                    }
                } finally {
                    try { keys.close() } catch (_: Throwable) {}
                }
                count to key
            } finally {
                try { statement.close() } catch (_: Throwable) {}
            }
        }

    fun queryRows(
        con: SqlConnection?,
        command: SqlCommand,
        columns: List<NativeSelectColumn>
    ): List<List<Any?>> =
        useConnection(con) { connection ->
            val rows = mutableListOf<List<Any?>>()
            executor.forEachQuery(connection, command) { rs ->
                val count = rs.getMetaData().getColumnCount()
                val row = mutableListOf<Any?>()
                for (index in 0 until count) {
                    val prop = columns.getOrNull(index)?.prop
                    row.add(readNativeValue(rs, index + 1, prop))
                }
                rows.add(row)
            }
            rows
        }

    fun queryOneRow(
        con: SqlConnection?,
        command: SqlCommand,
        columns: List<NativeSelectColumn>
    ): List<Any?>? =
        useConnection(con) { connection ->
            executor.executeQuery(connection, command) { rs ->
                val count = rs.getMetaData().getColumnCount()
                val row = mutableListOf<Any?>()
                for (index in 0 until count) {
                    val prop = columns.getOrNull(index)?.prop
                    row.add(readNativeValue(rs, index + 1, prop))
                }
                row
            }
        }

    fun <R> executeInTransaction(block: () -> R): R =
        useConnection(null) { connection ->
            val oldAutoCommit = connection.getAutoCommit()
            if (!oldAutoCommit) {
                return@useConnection block()
            }
            connection.setAutoCommit(false)
            try {
                val result = block()
                connection.commit()
                result
            } catch (ex: Throwable) {
                try {
                    connection.rollback()
                } catch (_: Throwable) {
                }
                throw ex
            } finally {
                try {
                    connection.setAutoCommit(true)
                } catch (_: Throwable) {
                }
            }
        }
}

private class RuntimeExecutorAdapter(
    private val execute: org.babyfish.jimmer.sql.runtime.Executor
) : DbExecutor {

    private fun args(
        connection: DbConnection,
        command: SqlCommand,
        purpose: org.babyfish.jimmer.sql.runtime.ExecutionPurpose,
        block: (DbPreparedStatement, org.babyfish.jimmer.sql.runtime.Executor.Args<*>) -> Any?
    ): org.babyfish.jimmer.sql.runtime.Executor.Args<Any?> =
        org.babyfish.jimmer.sql.runtime.Executor.Args(
            sqlClient = null,
            con = connection,
            sql = command.sql,
            variables = command.parameters.map { it.value },
            variablePositions = command.parameters.map { it.index },
            purpose = purpose,
            statementFactory = null,
            block = { stmt, arg -> block(stmt, arg) }
        )

    override fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? {
        @Suppress("UNCHECKED_CAST")
        val result = execute.execute(args(connection, command, org.babyfish.jimmer.sql.runtime.ExecutionPurpose.QUERY) { stmt, _ ->
            var rs: DbResultSet? = null
            try {
                rs = stmt.executeQuery()
                if (rs.next()) mapper(rs) else null
            } finally {
                try { rs?.close() } catch (_: Throwable) {}
            }
        })
        return result as T?
    }

    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int =
        execute.execute(args(connection, command, org.babyfish.jimmer.sql.runtime.ExecutionPurpose.UPDATE) { stmt, _ ->
            stmt.executeUpdate()
        }) as Int

    override fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int =
        execute.execute(args(connection, command, org.babyfish.jimmer.sql.runtime.ExecutionPurpose.QUERY) { stmt, _ ->
            var rs: DbResultSet? = null
            try {
                rs = stmt.executeQuery()
                var count = 0
                while (rs.next()) {
                    consumer(rs)
                    count++
                }
                count
            } finally {
                try { rs?.close() } catch (_: Throwable) {}
            }
        }) as Int

    override fun executeBatch(connection: DbConnection, command: SqlCommand): List<Int> =
        @Suppress("UNCHECKED_CAST")
        execute.execute(args(connection, command, org.babyfish.jimmer.sql.runtime.ExecutionPurpose.UPDATE) { stmt, _ ->
            stmt.addBatch()
            stmt.executeBatch()
        }) as List<Int>
}
