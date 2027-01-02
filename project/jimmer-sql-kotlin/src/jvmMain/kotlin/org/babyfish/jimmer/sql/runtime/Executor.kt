package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.slf4j.Logger
import org.slf4j.event.Level
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException
import java.util.function.BiFunction

actual interface Executor {

    actual fun <R> execute(args: Args<R>): R

    actual fun executeBatch(
        con: Connection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: JSqlClientImplementor
    ): BatchContext = executeBatch(
        con,
        sql,
        generatedIdProp,
        purpose,
        sqlClient,
        sqlClient.isConstraintViolationTranslatable
    )

    actual fun executeBatch(
        con: Connection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: JSqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): BatchContext

    /**
     * This method will never be invoked unless the current operation is cursor-style
     * execution such as `Query.forEach` or selection streaming.
     *
     * For cursor-style execution, this method gives SQL loggers a chance to print SQL
     * before row consumption or children fetching.
     */
    actual fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: JSqlClientImplementor
    ) {
    }

    actual fun closeCursor(cursorId: Long) {
    }

    actual class Args<R> : ExceptionTranslator.Args {

        @JvmField
        val sqlClient: JSqlClientImplementor

        @JvmField
        val con: Connection?

        @JvmField
        val sql: String

        @JvmField
        val variables: List<@JvmSuppressWildcards Any?>

        @JvmField
        val variablePositions: List<@JvmSuppressWildcards Int>?

        @JvmField
        val purpose: ExecutionPurpose

        private val exceptionTranslator: ExceptionTranslator<*>?

        @JvmField
        val ctx: ExecutorContext?

        @JvmField
        val statementFactory: StatementFactory?

        @JvmField
        val block: SqlFunction<PreparedStatement, R>

        /**
         * If non-null, it means the current callback is not normal operation,
         * but `Query.forEach`
         */
        @JvmField
        val closingCursorId: Long?

        constructor(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>?,
            purpose: ExecutionPurpose,
            exceptionTranslator: ExceptionTranslator<*>?,
            statementFactory: StatementFactory?,
            block: SqlFunction<PreparedStatement, R>
        ) {
            this.sqlClient = sqlClient
            this.con = con
            this.sql = sql
            this.variables = variables
            this.variablePositions = variablePositions
            this.purpose = purpose
            this.exceptionTranslator = exceptionTranslator ?: sqlClient.exceptionTranslator
            this.ctx = ExecutorContext.create(sqlClient)
            this.statementFactory = statementFactory
            this.block = block
            this.closingCursorId = null
        }

        constructor(
            sqlClient: JSqlClientImplementor,
            con: Connection?,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>?,
            purpose: ExecutionPurpose,
            statementFactory: StatementFactory?,
            block: SqlFunction<PreparedStatement, R>,
            closingCursorId: Long
        ) {
            this.sqlClient = sqlClient
            this.con = con
            this.sql = sql
            this.variables = variables
            this.variablePositions = variablePositions
            this.purpose = purpose
            this.exceptionTranslator = null
            this.ctx = ExecutorContext.create(sqlClient)
            this.statementFactory = statementFactory
            this.block = block
            this.closingCursorId = closingCursorId
        }

        override fun sqlClient(): JSqlClientImplementor = sqlClient

        override fun sql(): String = sql

        override fun purpose(): ExecutionPurpose = purpose

        fun getExceptionTranslator(): ExceptionTranslator<*>? = exceptionTranslator

        override fun ctx(): ExecutorContext? = ctx
    }

    actual interface BatchContext : ExceptionTranslator.Args, AutoCloseable {
        override fun sqlClient(): JSqlClientImplementor

        override fun sql(): String

        override fun purpose(): ExecutionPurpose

        override fun ctx(): ExecutorContext?

        fun add(variables: List<@JvmSuppressWildcards Any>)

        fun execute(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception>?
        ): IntArray

        fun generatedIds(): Array<Any?>

        fun addExecutedListener(listener: Runnable?)

        override fun close()
    }

    companion object {

        @JvmStatic
        fun log(): Executor = ExecutorForLog.wrap(DefaultExecutor.INSTANCE, null, Level.INFO)

        /**
         * Log the SQL execution result with the specified level
         */
        @JvmStatic
        fun log(level: Level): Executor = ExecutorForLog.wrap(DefaultExecutor.INSTANCE, null, level)

        @JvmStatic
        fun log(executor: Executor?): Executor = ExecutorForLog.wrap(executor, null, Level.INFO)

        /**
         * Log the SQL execution result with the specified level
         */
        @JvmStatic
        fun log(executor: Executor?, level: Level): Executor = ExecutorForLog.wrap(executor, null, level)

        @JvmStatic
        fun log(logger: Logger?): Executor = ExecutorForLog.wrap(DefaultExecutor.INSTANCE, logger, Level.INFO)

        /**
         * Log the SQL execution result with the specified level
         */
        @JvmStatic
        fun log(logger: Logger?, level: Level): Executor =
            ExecutorForLog.wrap(DefaultExecutor.INSTANCE, logger, level)

        @JvmStatic
        fun log(executor: Executor?, logger: Logger?): Executor =
            ExecutorForLog.wrap(executor, logger, Level.INFO)

        /**
         * Log the SQL execution result with the specified level
         */
        @JvmStatic
        fun log(executor: Executor?, logger: Logger?, level: Level): Executor =
            ExecutorForLog.wrap(executor, logger, level)

        @JvmStatic
        fun validateMutationConnection(con: Connection) {
            try {
                if (con.autoCommit) {
                    throw ExecutionException(
                        "When configuration about mutation-transaction-required" +
                            "(Either global configuration or mutation operation level configuration) is enabled, " +
                            "the mutation operation must be executed " +
                            "based on JDBC connection without auto commit, " +
                            "Do you forget to open transaction?"
                    )
                }
            } catch (e: SQLException) {
                throw ExecutionException(
                    "Failed to retrieve the auto-commit mode of the connection"
                )
            }
        }
    }
}
