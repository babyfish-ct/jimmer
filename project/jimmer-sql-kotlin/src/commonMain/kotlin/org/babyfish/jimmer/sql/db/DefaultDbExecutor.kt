package org.babyfish.jimmer.sql.db

/**
 * Driver-independent executor for [DbConnection] implementations.
 *
 * The executor owns statement lifecycle and parameter binding. Drivers only
 * implement connection/statement/result-set primitives.
 */
open class DefaultDbExecutor : DbExecutor {

    override fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? {
        val prepared = connection.prepareStatement(command.sql)
        var result: DbResultSet? = null
        try {
            bindParameters(prepared, command)
            result = prepared.executeQuery()
            return if (result.next()) mapper(result) else null
        } finally {
            if (result != null) {
                closeQuietly(result)
            }
            closeQuietly(prepared)
        }
    }

    override fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int {
        val prepared = connection.prepareStatement(command.sql)
        var result: DbResultSet? = null
        try {
            bindParameters(prepared, command)
            result = prepared.executeQuery()
            var count = 0
            while (result.next()) {
                consumer(result)
                count++
            }
            return count
        } finally {
            if (result != null) {
                closeQuietly(result)
            }
            closeQuietly(prepared)
        }
    }

    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        val prepared = connection.prepareStatement(command.sql)
        try {
            bindParameters(prepared, command)
            return prepared.executeUpdate()
        } finally {
            closeQuietly(prepared)
        }
    }

    override fun executeBatch(connection: DbConnection, command: SqlCommand): List<Int> {
        val prepared = connection.prepareStatement(command.sql)
        try {
            if (command.batchParameters.isEmpty()) {
                bindParameters(prepared, command)
                prepared.addBatch()
            } else {
                for (row in command.batchParameters) {
                    for (parameter in row) {
                        if (parameter.index < 1) {
                            throw DbException("Parameter index must be positive: ${parameter.index}")
                        }
                        prepared.bind(parameter.index, parameter.value, parameter.type)
                    }
                    prepared.addBatch()
                }
            }
            return prepared.executeBatch()
        } finally {
            closeQuietly(prepared)
        }
    }

    protected fun bindParameters(statement: DbPreparedStatement, command: SqlCommand) {
        for (parameter in command.parameters) {
            if (parameter.index < 1) {
                throw DbException("Parameter index must be positive: ${parameter.index}")
            }
            statement.bind(parameter.index, parameter.value, parameter.type)
        }
    }

    protected fun closeQuietly(closeable: DbCloseable) {
        try {
            closeable.close()
        } catch (_: RuntimeException) {
            // Preserve the primary SQL exception.
        }
    }
}
