package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException
import java.sql.Savepoint
import java.sql.Statement
import java.util.ArrayList
import java.util.function.BiFunction

open class DefaultExecutor internal constructor() : Executor {

    override fun <R> execute(args: Executor.Args<R>): R {
        val sql = args.sql
        val variables = args.variables
        val sqlClient = args.sqlClient
        try {
            val stmt = args.statementFactory?.preparedStatement(args.con!!, sql)
                ?: args.con!!.prepareStatement(sql)
            stmt.use { preparedStatement ->
                setParameters(preparedStatement, variables, sqlClient)
                return args.block.apply(preparedStatement, args)
            }
        } catch (ex: Exception) {
            throw translate(args, ex)
        }
    }

    override fun executeBatch(
        con: Connection,
        sql: String,
        generatedIdProp: ImmutableProp?,
        purpose: ExecutionPurpose,
        sqlClient: JSqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ): Executor.BatchContext =
        BatchContextImpl(
            con,
            sql,
            generatedIdProp,
            purpose,
            ExecutorContext.create(sqlClient),
            sqlClient,
            constraintViolationTranslatable
        )

    private class BatchContextImpl(
        con: Connection,
        private val sql: String,
        private val generatedIdProp: ImmutableProp?,
        private val purpose: ExecutionPurpose,
        private val executorContext: ExecutorContext?,
        private val sqlClient: JSqlClientImplementor,
        constraintViolationTranslatable: Boolean
    ) : Executor.BatchContext {

        private val savepoint: Savepoint? =
            if (constraintViolationTranslatable) SavepointManager.setIfNeeded(con, sqlClient) else null

        private val statement: PreparedStatement

        private var batchCount: Int = 0

        private var executedListeners: MutableList<Runnable>? = null

        init {
            statement = try {
                if (generatedIdProp != null) {
                    val idGenerator = sqlClient.generatorContext
                        .getIdGenerator(generatedIdProp.declaringType)
                    if (idGenerator is SequenceIdGenerator) {
                        con.prepareStatement(sql, intArrayOf(1))
                    } else {
                        con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
                    }
                } else {
                    con.prepareStatement(sql)
                }
            } catch (ex: SQLException) {
                throw ExecutionException(
                    "Cannot create the batch SQL statement: $sql",
                    ex
                )
            }
        }

        override fun sqlClient(): JSqlClientImplementor = sqlClient

        override fun sql(): String = sql

        override fun purpose(): ExecutionPurpose = purpose

        override fun ctx(): ExecutorContext? = executorContext

        override fun add(variables: List<@JvmSuppressWildcards Any?>) {
            try {
                setParameters(statement, variables, sqlClient)
                statement.addBatch()
                batchCount++
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot add batch into the batch SQL statement: " +
                        sql +
                        ", variables: " +
                        variables,
                    ex
                )
            }
        }

        override fun execute(
            exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
        ): IntArray {
            try {
                return statement.executeBatch()
            } catch (ex: SQLException) {
                SavepointManager.rollback(SavepointManager.ConnectionSupplier { statement.connection }, savepoint)
                if (exceptionTranslator != null) {
                    val translatedException = exceptionTranslator.apply(ex, this)
                    if (translatedException != null) {
                        throwException(translatedException)
                    }
                } else {
                    val defaultExceptionTranslator = sqlClient.exceptionTranslator
                    if (defaultExceptionTranslator != null) {
                        val translatedException = defaultExceptionTranslator.translate(ex, this)
                        if (translatedException != null) {
                            throwException(translatedException)
                        }
                    }
                }
                throwException(ex)
                throw AssertionError("Internal bug")
            }
        }

        private fun throwException(ex: Exception) {
            if (ex is RuntimeException) {
                throw ex
            }
            throw ExecutionException(
                "Cannot execute the batch SQL statement: $sql",
                ex
            )
        }

        override fun generatedIds(): Array<Any?> {
            if (generatedIdProp == null) {
                return EMPTY_GENERATED_IDS
            }
            val ids = arrayOfNulls<Any?>(batchCount)
            var index = 0
            val idReader = sqlClient.getReader(generatedIdProp)!!
            try {
                statement.generatedKeys.use { rs ->
                    while (rs.next()) {
                        if (index == batchCount) {
                            throw ExecutionException(
                                "Too many generated ids for batch SQL statement: $sql"
                            )
                        }
                        ids[index++] = idReader.read(rs, Reader.Context(null, sqlClient))
                    }
                }
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot get generated ids for batch SQL statement: $sql",
                    ex
                )
            }
            return ids
        }

        override fun addExecutedListener(listener: Runnable?) {
            if (listener == null) {
                return
            }
            var listeners = executedListeners
            if (listeners == null) {
                listeners = ArrayList()
                executedListeners = listeners
            }
            listeners.add(listener)
        }

        override fun close() {
            try {
                try {
                    SavepointManager.release(SavepointManager.ConnectionSupplier { statement.connection }, savepoint)
                } finally {
                    statement.close()
                }
            } catch (ex: SQLException) {
                throw ExecutionException(
                    "Cannot execute the batch SQL statement: $sql",
                    ex
                )
            } finally {
                val listeners = executedListeners
                if (listeners != null) {
                    for (runnable in listeners) {
                        runnable.run()
                    }
                }
            }
        }

        companion object {

            private val EMPTY_GENERATED_IDS = arrayOfNulls<Any?>(0)
        }
    }

    companion object {

        @JvmField
        val INSTANCE: DefaultExecutor = DefaultExecutor()

        @JvmStatic
        @Throws(Exception::class)
        fun setParameters(
            stmt: PreparedStatement,
            variables: List<@JvmSuppressWildcards Any?>,
            sqlClient: JSqlClientImplementor
        ) {
            val parameterIndex = ParameterIndex()
            for (variable in variables) {
                if (variable is DbLiteral) {
                    variable.setParameter(
                        stmt,
                        parameterIndex,
                        sqlClient
                    )
                } else if (variable is TypedList<*>) {
                    stmt.setArray(
                        parameterIndex.get(),
                        stmt.connection.createArrayOf(variable.sqlElementType, variable.toArray())
                    )
                } else {
                    stmt.setObject(parameterIndex.get(), variable)
                }
            }
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun translate(args: Executor.Args<*>, ex: Exception): RuntimeException {
            val exceptionTranslator =
                args.getExceptionTranslator() as ExceptionTranslator<Exception>?
            val translatedException: Exception? =
                if (exceptionTranslator == null) {
                    ex
                } else {
                    exceptionTranslator.translate(ex, args)
                }
            if (translatedException is RuntimeException) {
                return translatedException
            }
            return ExecutionException(
                "Cannot execute SQL statement: " +
                    args.sql +
                    ", variables: " +
                    args.variables,
                translatedException
            )
        }
    }
}
