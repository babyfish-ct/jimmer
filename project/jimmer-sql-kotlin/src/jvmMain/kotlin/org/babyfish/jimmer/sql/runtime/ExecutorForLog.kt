package org.babyfish.jimmer.sql.runtime

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import java.sql.SQLException
import java.util.ArrayList
import java.util.Collections
import java.util.function.BiFunction
import java.util.function.Function
import java.util.function.Predicate

open class ExecutorForLog protected constructor(
    raw: Executor,
    logger: Logger?,
    level: Level?
) : AbstractExecutorProxy(raw) {

    @JvmField
    protected val logger: Logger = logger ?: LOGGER

    open fun getLogger(): Logger = logger

    @JvmField
    protected val level: Level = level ?: Level.INFO

    protected constructor(raw: Executor, logger: Logger?) : this(raw, logger, null)

    override fun <R> execute(args: Executor.Args<R>): R {
        if (!isEnabled(logger, level)) {
            return raw.execute(args)
        }
        if (args.sqlClient.sqlFormatter.isPretty) {
            return prettyLog(args)
        }
        return simpleLog(args)
    }

    /**
     * Log a message with a given level.
     *
     * @param message the message to log
     */
    protected open fun log(message: String, vararg args: Any?) {
        ExecutorForLog.log(logger, level, message, *args)
    }

    override fun openCursor(
        cursorId: Long,
        sql: String,
        variables: List<@JvmSuppressWildcards Any?>,
        variablePositions: List<@JvmSuppressWildcards Int>?,
        purpose: ExecutionPurpose,
        ctx: ExecutorContext?,
        sqlClient: JSqlClientImplementor
    ) {
        super.openCursor(cursorId, sql, variables, variablePositions, purpose, ctx, sqlClient)
        if (!isEnabled(logger, level)) {
            return
        }
        val builder = StringBuilder()
        builder.append("Open cursor(").append(cursorId).append(')').append(ExecutorForLog.REQUEST).append('\n')
        appendPrettyRequest(
            builder,
            sql,
            variables,
            variablePositions,
            purpose,
            ctx,
            sqlClient
        )
        log(builder.toString())
    }

    override fun closeCursor(cursorId: Long) {
        super.closeCursor(cursorId)
        if (!isEnabled(logger, level)) {
            return
        }
        log(ExecutorForLog.RESPONSE + "Close cursor($cursorId)")
    }

    override fun recreate(raw: Executor): AbstractExecutorProxy =
        ExecutorForLog(raw, logger, level)

    override fun createBatch(raw: Executor.BatchContext): Batch =
        Batch(raw, logger, level)

    private fun <R> simpleLog(args: Executor.Args<R>): R {
        val ctx = args.ctx
        val sql = args.sql
        val variables = args.variables
        if (ctx == null) {
            log(
                "jimmer> sql: " +
                    sql +
                    ", variables: " +
                    variables +
                    ", purpose: " +
                    args.purpose
            )
        } else {
            LoggerFactory.getLogger(ctx.primaryElement.className)
            log(
                "jimmer> sql: " +
                    sql +
                    ", variables: " +
                    variables +
                    ", purpose: " +
                    args.purpose
            )
            for (element in ctx.matchedElements) {
                log(
                    "jimmer stacktrace-element)> {}",
                    element
                )
            }
        }
        return raw.execute(args)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <R> prettyLog(args: Executor.Args<R>): R {
        var result: Any? = null
        var throwable: Throwable? = null
        var millis = System.currentTimeMillis()
        try {
            result = raw.execute(args)
        } catch (ex: RuntimeException) {
            throwable = ex
        } catch (ex: Error) {
            throwable = ex
        }
        millis = System.currentTimeMillis() - millis
        var affectedRowCount = -1
        val ch = args.sql[0]
        if ((ch == 'i' || ch == 'u' || ch == 'd') && result is Int) {
            affectedRowCount = result as Int
        }

        val builder = StringBuilder()
        if (args.closingCursorId == null) {
            builder.append("Execute SQL").append(ExecutorForLog.REQUEST).append('\n')
            appendPrettyRequest(
                builder,
                args.sql,
                args.variables,
                args.variablePositions,
                args.purpose,
                args.ctx,
                args.sqlClient
            )
        }
        appendPrettyResponse(
            builder,
            affectedRowCount,
            throwable,
            millis
        )
        if (args.closingCursorId != null) {
            builder.append(ExecutorForLog.RESPONSE).append("Close cursor(").append(args.closingCursorId).append(')')
        } else {
            val currentCourseId = Cursors.currentCursorId()
            if (currentCourseId != null) {
                builder.append("CursorId: ").append(currentCourseId).append('\n')
            }
            builder.append(ExecutorForLog.RESPONSE).append("Execute SQL")
        }

        log(builder.toString())

        if (throwable is RuntimeException) {
            throw throwable
        }
        if (throwable != null) {
            throw throwable as Error
        }
        return result as R
    }

    protected class Batch(
        raw: Executor.BatchContext,
        private val logger: Logger,
        private val level: Level
    ) : AbstractExecutorProxy.Batch(raw) {

        private val variableMatrix: MutableList<List<@JvmSuppressWildcards Any?>> = ArrayList()

        override fun sqlClient(): JSqlClientImplementor = raw.sqlClient()

        override fun sql(): String = raw.sql()

        override fun purpose(): ExecutionPurpose = raw.purpose()

        override fun ctx(): ExecutorContext? = raw.ctx()

        override fun add(variables: List<@JvmSuppressWildcards Any?>) {
            raw.add(variables)
            variableMatrix.add(variables)
        }

        override fun execute(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
        ): IntArray {
            if (!ExecutorForLog.isEnabled(logger, level)) {
                return raw.execute(exceptionTranslator)
            }
            if (raw.sqlClient().sqlFormatter.isPretty) {
                return prettyLog(exceptionTranslator)
            }
            return simpleLog(exceptionTranslator)
        }

        /**
         * Log a message with a given level.
         *
         * @param message the message to log
         */
        protected open fun log(message: String, vararg args: Any?) {
            ExecutorForLog.log(logger, level, message, *args)
        }

        override fun generatedIds(): Array<Any?> = raw.generatedIds()

        override fun addExecutedListener(listener: Runnable?) {
            raw.addExecutedListener(listener)
        }

        override fun close() {
            raw.close()
        }

        private fun simpleLog(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
        ): IntArray {
            val ectx = raw.ctx()
            val builder = StringBuilder()
            builder.append("{")
            val size = variableMatrix.size
            for (i in 0 until size) {
                if (i != 0) {
                    builder.append(", ")
                }
                builder.append("batch-").append(i).append(": ")
                builder.append(variableMatrix[i])
            }
            builder.append("}")
            if (ectx == null) {
                log(
                    "jimmer> sql: " +
                        raw.sql() +
                        ", variables: " +
                        builder +
                        ", purpose: " +
                        raw.purpose()
                )
            } else {
                LoggerFactory.getLogger(ectx.primaryElement.className)
                log(
                    "jimmer> sql: " +
                        raw.sql() +
                        ", variables: " +
                        builder +
                        ", purpose: " +
                        raw.purpose()
                )
                for (element in ectx.matchedElements) {
                    log(
                        "jimmer stacktrace-element)> {}",
                        element
                    )
                }
            }
            return raw.execute(exceptionTranslator)
        }

        private fun prettyLog(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
        ): IntArray {
            var rowCounts: IntArray? = null
            var throwable: Throwable? = null
            var millis = System.currentTimeMillis()
            try {
                rowCounts = raw.execute(exceptionTranslator)
            } catch (ex: RuntimeException) {
                throwable = ex
            } catch (ex: Error) {
                throwable = ex
            }
            millis = System.currentTimeMillis() - millis
            var affectedRowCount = -1
            val ch = raw.sql()[0]
            if ((ch == 'i' || ch == 'u' || ch == 'd') && rowCounts != null) {
                affectedRowCount = 0
                for (rowCount in rowCounts) {
                    affectedRowCount += rowCount
                }
            }

            val builder = StringBuilder()
            builder.append("Execute SQL").append(ExecutorForLog.REQUEST).append('\n')
            ExecutorForLog.appendPrettyRequest(
                builder,
                raw.sql(),
                Collections.emptyList(),
                null,
                raw.purpose(),
                raw.ctx(),
                raw.sqlClient()
            )
            val size = variableMatrix.size
            for (i in 0 until size) {
                builder.append("batch-").append(i).append(": ")
                builder.append(variableMatrix[i]).append('\n')
            }
            ExecutorForLog.appendPrettyResponse(
                builder,
                affectedRowCount,
                throwable,
                millis
            )
            log(builder.toString())

            if (throwable is RuntimeException) {
                throw throwable
            }
            if (throwable != null) {
                throw throwable as Error
            }
            return rowCounts!!
        }
    }

    companion object {

        private val LOGGER: Logger = LoggerFactory.getLogger(ExecutorForLog::class.java)

        private const val REQUEST = "===>"

        private const val RESPONSE = "<==="

        @JvmStatic
        fun wrap(raw: Executor, logger: Logger?): Executor =
            wrap(raw, logger, Level.INFO)

        @JvmStatic
        fun wrap(raw: Executor, logger: Logger?, level: Level?): Executor =
            applier(
                ExecutorForLog::class.java,
                Predicate<ExecutorForLog> { p -> p.getLogger() === logger },
                Function<Executor, ExecutorForLog> { r -> ExecutorForLog(r, logger, level) }
            ).applyTo(raw)

        @JvmStatic
        private fun isEnabled(logger: Logger, level: Level): Boolean =
            when (level) {
                Level.ERROR -> logger.isErrorEnabled()
                Level.WARN -> logger.isWarnEnabled()
                Level.INFO -> logger.isInfoEnabled()
                Level.DEBUG -> logger.isDebugEnabled()
                Level.TRACE -> logger.isTraceEnabled()
                else -> throw AssertionError("Unexpected log level: $level")
            }

        @JvmStatic
        private fun log(logger: Logger, level: Level, message: String, vararg args: Any?) {
            when (level) {
                Level.ERROR -> logger.error(message, *args)
                Level.WARN -> logger.warn(message, *args)
                Level.INFO -> logger.info(message, *args)
                Level.DEBUG -> logger.debug(message, *args)
                Level.TRACE -> logger.trace(message, *args)
                else -> throw AssertionError("Unexpected log level: $level")
            }
        }

        @JvmStatic
        private fun appendPrettyRequest(
            builder: StringBuilder,
            sql: String,
            variables: List<@JvmSuppressWildcards Any?>,
            variablePositions: List<@JvmSuppressWildcards Int>?,
            purpose: ExecutionPurpose,
            ctx: ExecutorContext?,
            sqlClient: JSqlClientImplementor
        ) {
            if (ctx != null) {
                builder.append("--- Business related stack trace information ---\n")
                for (element in ctx.matchedElements) {
                    builder.append(element).append('\n')
                }
            }

            builder.append("Purpose: ").append(purpose).append('\n')

            builder.append("SQL: ")
            if (variablePositions == null) {
                builder.append(sql)
            } else {
                sqlClient.sqlFormatter.append(
                    builder,
                    sql,
                    variables,
                    variablePositions,
                    sqlClient.dialect
                )
            }
            builder.append('\n')
        }

        @JvmStatic
        private fun appendPrettyResponse(
            builder: StringBuilder,
            affectedRowCount: Int,
            throwable: Throwable?,
            millis: Long
        ) {
            if (affectedRowCount != -1) {
                builder.append("Affected row count: ").append(affectedRowCount).append('\n')
            }
            if (throwable == null) {
                builder.append("JDBC response status: success\n")
            } else {
                builder.append("JDBC response status: failed<").append(throwable.javaClass.name).append(">\n")
            }
            builder.append("Time cost: ").append(millis).append("ms\n")
        }
    }
}
