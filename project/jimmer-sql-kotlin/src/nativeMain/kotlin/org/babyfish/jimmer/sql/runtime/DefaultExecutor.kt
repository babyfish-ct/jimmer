package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionContext
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DefaultDbExecutor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter

/**
 * Native default [Executor] backed by the database-neutral [DbPreparedStatement] SPI.
 * Database drivers are intentionally outside this module; applications provide
 * [DbConnection] instances through a connection provider or explicit connection.
 */
open class DefaultExecutor : Executor {

    private val activeCursors = mutableMapOf<Long, CursorState>()
    private val dbExecutor: DbExecutor = DefaultDbExecutor()

    private class CursorState(
        val sql: String,
        val variables: List<Any?>,
        val purpose: ExecutionPurpose
    )

    override fun <R> execute(args: Executor.Args<R>): R {
        val block = args.block
            ?: throw UnsupportedOperationException(
                "DefaultExecutor requires Executor.Args.block to be supplied"
            )
        val explicit = args.con
        val connection = if (explicit != null) {
            explicit
        } else {
            DbConnectionContext.currentConnection()
                ?: throw IllegalStateException(
                    "No DbConnection is supplied; configure a DbConnectionProvider or pass Executor.Args.con"
                )
        }
        val statement = args.statementFactory?.preparedStatement(connection, args.sql)
            ?: connection.prepareStatement(args.sql)
        try {
            bind(statement, args.variables, args.variablePositions)
            return block(statement, args)
        } finally {
            statement.close()
        }
    }

    override fun executeBatch(
        con: SqlConnection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: SqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): Executor.BatchContext {
        val connection = unwrap(con)
        val statement = connection.prepareStatement(sql, generatedIdProp != null)
        return NativeBatchContext(connection, statement)
    }

    override fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<Any?>,
        variablePositions: List<Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: SqlClientImplementor
    ) {
        if (activeCursors.containsKey(cursorId)) {
            throw IllegalStateException("Cursor $cursorId is already open")
        }
        activeCursors[cursorId] = CursorState(sql, variables, purpose)
        Cursors.setCurrentCursorId(cursorId)
    }

    override fun closeCursor(cursorId: Long) {
        if (activeCursors.remove(cursorId) != null && Cursors.currentCursorId() == cursorId) {
            Cursors.setCurrentCursorId(null)
        }
    }

    private fun bind(
        statement: DbPreparedStatement,
        variables: List<Any?>,
        positions: List<Int>?
    ) {
        if (positions != null) {
            for (i in variables.indices) {
                statement.bind(positions[i], variables[i])
            }
        } else {
            for (i in variables.indices) {
                statement.bind(i + 1, variables[i])
            }
        }
    }

    private fun unwrap(con: SqlConnection): DbConnection = con

    private class NativeBatchContext(
        private val connection: DbConnection,
        private val statement: DbPreparedStatement
    ) : Executor.BatchContext {
        private val batches = mutableListOf<List<Any?>>()
        private var closed = false

        override fun add(variables: List<Any?>): Int {
            batches.add(variables)
            return batches.size
        }

        override fun execute(): List<Int> {
            if (closed) throw IllegalStateException("Batch context is closed")
            val result = mutableListOf<Int>()
            for (variables in batches) {
                for (i in variables.indices) {
                    statement.bind(i + 1, variables[i])
                }
                statement.addBatch()
                result.addAll(statement.executeBatch())
                statement.clearParameters()
            }
            return result
        }

        override fun close() {
            if (!closed) {
                closed = true
                statement.close()
            }
        }
    }
}
