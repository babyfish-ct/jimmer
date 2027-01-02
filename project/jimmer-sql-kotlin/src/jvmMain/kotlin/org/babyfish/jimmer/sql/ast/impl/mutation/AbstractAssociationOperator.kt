package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import org.babyfish.jimmer.sql.runtime.SavepointManager
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.SqlFunction
import org.babyfish.jimmer.sql.runtime.StatementFactory
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.SQLException
import java.sql.Savepoint
import java.util.function.BiFunction
import java.util.function.Function
import java.util.function.Predicate

abstract class AbstractAssociationOperator(
    @JvmField val sqlClient: JSqlClientImplementor,
    @JvmField val con: Connection?,
    @JvmField val batchForbidden: Boolean,
    @JvmField val exceptionTranslator: ExceptionTranslator<*>?
) {

    fun <R> execute(builder: SqlBuilder, statementExecutor: SqlFunction<PreparedStatement, R>): R {
        val sqlResult: Tuple3<String, List<Any?>, List<Int>?> = builder.build()
        val args = Executor.Args<R>(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            ExecutionPurpose.MUTATE,
            exceptionTranslator,
            null,
            statementExecutor
        )
        return sqlClient.executor.execute(args)
    }

    fun execute(builder: SqlBuilder): Int =
        execute(builder, SqlFunction { stmt, _ -> stmt.executeUpdate() })

    fun execute(
        builder: BatchSqlBuilder,
        rows: Collection<*>,
        exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
    ): Int {
        val rowCounts = executeImpl(builder, rows, exceptionTranslator)
        return sumRowCount(rowCounts)
    }

    open fun sumRowCount(rowCounts: IntArray): Int {
        var sumRowCount = 0
        for (rowCount in rowCounts) {
            if (rowCount > 0) {
                sumRowCount += rowCount
            }
        }
        return sumRowCount
    }

    open fun executeImpl(
        builder: BatchSqlBuilder,
        rows: Collection<*>,
        exceptionTranslator: BiFunction<SQLException, ExceptionTranslator.Args, Exception?>?
    ): IntArray {
        val sqlTuple: Tuple3<String, BatchSqlBuilder.VariableMapper, List<Int>?> = builder.build()
        if (rows.size < 2 || batchForbidden) {
            val executor: Executor = sqlClient.executor
            val sql: String = sqlTuple._1
            val mapper: BatchSqlBuilder.VariableMapper = sqlTuple._2
            val rowCounts = IntArray(rows.size)
            var rowIndex = 0
            for (row in rows) {
                val variables: List<Any?> = mapper.variables(row)
                val translator = exceptionTranslator
                val args = Executor.Args<Int>(
                    sqlClient,
                    con,
                    sql,
                    variables,
                    sqlTuple._3,
                    ExecutionPurpose.MUTATE,
                    ExceptionTranslator<Exception> { ex, args0 ->
                        if (ex is SQLException) {
                            translator?.apply(ex, args0!!) ?: ex
                        } else {
                            ex
                        }
                    },
                    StatementFactory { connection, sql0 -> connection.prepareStatement(sql0) },
                    SqlFunction<PreparedStatement, Int> { stmt, args ->
                        val savepoint: Savepoint? = if (sqlClient.isConstraintViolationTranslatable) {
                            SavepointManager.setIfNeeded(args.con!!, sqlClient)
                        } else {
                            null
                        }
                        try {
                            stmt.executeUpdate()
                        } catch (ex: SQLException) {
                            val supplier = SavepointManager.ConnectionSupplier { stmt.connection }
                            SavepointManager.rollback(supplier, savepoint)
                            throw ex
                        } finally {
                            val supplier = SavepointManager.ConnectionSupplier { stmt.connection }
                            SavepointManager.release(supplier, savepoint)
                        }
                    }
                )
                rowCounts[rowIndex++] = executor.execute(args)
            }
            return rowCounts
        }
        val batchContext = sqlClient
            .executor
            .executeBatch(
                con!!,
                sqlTuple._1,
                null,
                ExecutionPurpose.command(QueryReason.NONE),
                sqlClient,
                sqlClient.isConstraintViolationTranslatable
            )
        try {
            val mapper: BatchSqlBuilder.VariableMapper = sqlTuple._2
            for (row in rows) {
                batchContext.add(mapper.variables(row) as List<Any>)
            }
            val translator = exceptionTranslator?.let {
                BiFunction<SQLException, ExceptionTranslator.Args, Exception> { ex, args ->
                    it.apply(ex, args) ?: ex
                }
            }
            return batchContext.execute(translator)
        } finally {
            batchContext.close()
        }
    }

    companion object {

        @JvmStatic
        fun createSubOperators(
            sqlClient: JSqlClientImplementor,
            path: MutationPath,
            disconnectingType: DisconnectingType,
            backPropCreator: Function<ImmutableProp, ChildTableOperator?>
        ): List<ChildTableOperator> =
            createSubOperators(
                sqlClient,
                path,
                disconnectingType,
                backPropCreator,
                Predicate { true }
            )

        @JvmStatic
        fun createSubOperators(
            sqlClient: JSqlClientImplementor,
            path: MutationPath,
            disconnectingType: DisconnectingType,
            backPropCreator: Function<ImmutableProp, ChildTableOperator?>,
            backPropFilter: Predicate<ImmutableProp>
        ): List<ChildTableOperator> {
            var subOperators: MutableList<ChildTableOperator>? = null
            if (path.parent == null || disconnectingType.isDelete()) {
                for (backProp in sqlClient.entityManager.getAllBackProps(path.type)) {
                    if (backProp.targetType.isAssignableFrom(path.type) &&
                        backProp.isColumnDefinition &&
                        disconnectingType != DisconnectingType.NONE &&
                        backPropFilter.test(backProp)
                    ) {
                        if (subOperators == null) {
                            subOperators = ArrayList()
                        }
                        val subOperator: ChildTableOperator? = backPropCreator.apply(backProp)
                        if (subOperator != null && subOperator.disconnectingType != DisconnectingType.NONE) {
                            subOperators.add(subOperator)
                        }
                    }
                }
            }
            return subOperators ?: emptyList()
        }

        @JvmStatic
        fun createMiddleTableOperators(
            sqlClient: JSqlClientImplementor,
            path: MutationPath,
            disconnectingType: DisconnectingType,
            propCreator: Function<ImmutableProp, MiddleTableOperator?>,
            backPropCreator: Function<ImmutableProp, MiddleTableOperator?>
        ): List<MiddleTableOperator> =
            createMiddleTableOperators(
                sqlClient,
                path,
                disconnectingType,
                propCreator,
                backPropCreator,
                Predicate { true },
                Predicate { true }
            )

        @JvmStatic
        fun createMiddleTableOperators(
            sqlClient: JSqlClientImplementor,
            path: MutationPath,
            disconnectingType: DisconnectingType,
            propCreator: Function<ImmutableProp, MiddleTableOperator?>,
            backPropCreator: Function<ImmutableProp, MiddleTableOperator?>,
            propFilter: Predicate<ImmutableProp>,
            backPropFilter: Predicate<ImmutableProp>
        ): List<MiddleTableOperator> {
            var middleTableOperators: MutableList<MiddleTableOperator>? = null
            for (prop in path.type.props.values) {
                if (prop.isMiddleTableDefinition && propFilter.test(prop)) {
                    if (middleTableOperators == null) {
                        middleTableOperators = ArrayList()
                    }
                    val middleTableOperator = propCreator.apply(prop)
                    if (middleTableOperator != null &&
                        isMiddleTableDeletable(middleTableOperator.middleTable, disconnectingType)
                    ) {
                        middleTableOperators.add(middleTableOperator)
                    }
                }
            }
            if (path.parent == null || disconnectingType.isDelete()) {
                for (backProp in sqlClient.entityManager.getAllBackProps(path.type)) {
                    if (backProp.targetType.isAssignableFrom(path.type) &&
                        backProp.isMiddleTableDefinition &&
                        backPropFilter.test(backProp)
                    ) {
                        if (middleTableOperators == null) {
                            middleTableOperators = ArrayList()
                        }
                        val middleTableOperator = backPropCreator.apply(backProp)
                        if (middleTableOperator != null &&
                            isMiddleTableDeletable(middleTableOperator.middleTable, disconnectingType)
                        ) {
                            middleTableOperators.add(middleTableOperator)
                        }
                    }
                }
            }
            return middleTableOperators ?: emptyList()
        }

        private fun isMiddleTableDeletable(
            middleTable: MiddleTable,
            disconnectingType: DisconnectingType
        ): Boolean {
            if (middleTable.isReadonly) {
                return false
            }
            if (disconnectingType == DisconnectingType.LOGICAL_DELETE) {
                return middleTable.isDeletedWhenEndpointIsLogicallyDeleted ||
                    middleTable.logicalDeletedInfo != null
            }
            if (disconnectingType == DisconnectingType.PHYSICAL_DELETE &&
                middleTable.isCascadeDeletedBySource
            ) {
                return false
            }
            return true
        }
    }
}
