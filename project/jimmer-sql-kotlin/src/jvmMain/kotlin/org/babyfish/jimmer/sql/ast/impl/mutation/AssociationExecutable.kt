package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import java.sql.Connection
import java.util.LinkedHashSet
import java.util.function.Function

class AssociationExecutable private constructor(
    @JvmField val sqlClient: JSqlClientImplementor,
    @JvmField val con: Connection?,
    private val associationType: AssociationType,
    private val reversed: Boolean,
    private val forDelete: Boolean,
    private val defaultCheckExistence: Boolean,
    private val defaultDeleteUnnecessary: Boolean,
    private val defaultDumbBatchAcceptable: Boolean,
    private val nullOrCheckedExistence: Boolean?,
    private val nullOrDeleteUnnecessary: Boolean?,
    private val nullOrDumbBatchAcceptable: Boolean?,
    idTuples: Collection<Tuple2<*, *>>
) : Executable<Int> {

    @Suppress("UNCHECKED_CAST")
    private val idTuples: Set<Tuple2<*, *>> =
        if (idTuples is Set<*>) {
            idTuples as Set<Tuple2<*, *>>
        } else {
            LinkedHashSet(idTuples)
        }

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        associationType: AssociationType,
        reversed: Boolean,
        forDelete: Boolean,
        defaultCheckExistence: Boolean,
        defaultDeleteUnnecessary: Boolean,
        defaultDumbBatchAcceptable: Boolean,
        idTuples: Collection<Tuple2<*, *>>
    ) : this(
        sqlClient,
        con,
        associationType,
        reversed,
        forDelete,
        defaultCheckExistence,
        defaultDeleteUnnecessary,
        defaultDumbBatchAcceptable,
        null,
        null,
        null,
        idTuples
    )

    @NewChain
    fun setCheckExistence(checkExistence: Boolean?): AssociationExecutable {
        if (nullOrCheckedExistence === checkExistence) {
            return this
        }
        return AssociationExecutable(
            sqlClient,
            con,
            associationType,
            reversed,
            forDelete,
            defaultCheckExistence,
            defaultDeleteUnnecessary,
            defaultDumbBatchAcceptable,
            checkExistence,
            nullOrDeleteUnnecessary,
            nullOrDumbBatchAcceptable,
            idTuples
        )
    }

    @NewChain
    fun setDeleteUnnecessary(deleteUnnecessary: Boolean?): AssociationExecutable {
        if (nullOrDeleteUnnecessary === deleteUnnecessary) {
            return this
        }
        return AssociationExecutable(
            sqlClient,
            con,
            associationType,
            reversed,
            forDelete,
            defaultCheckExistence,
            defaultDeleteUnnecessary,
            defaultDumbBatchAcceptable,
            nullOrCheckedExistence,
            deleteUnnecessary,
            nullOrDumbBatchAcceptable,
            idTuples
        )
    }

    @NewChain
    fun setDumbBatchAcceptable(dumbBatchAcceptable: Boolean?): AssociationExecutable {
        if (nullOrDumbBatchAcceptable === dumbBatchAcceptable) {
            return this
        }
        return AssociationExecutable(
            sqlClient,
            con,
            associationType,
            reversed,
            forDelete,
            defaultCheckExistence,
            defaultDeleteUnnecessary,
            defaultDumbBatchAcceptable,
            nullOrCheckedExistence,
            nullOrDeleteUnnecessary,
            dumbBatchAcceptable,
            idTuples
        )
    }

    override fun execute(con: Connection?): Int =
        execute(con, false)

    fun execute(con: Connection?, forceCheckingExistence: Boolean): Int =
        sqlClient
            .connectionManager
            .execute(
                con ?: this.con,
                Function<Connection, Int> { actualCon ->
                    executeImpl(actualCon, forceCheckingExistence)
                }
            )

    @Suppress("UNCHECKED_CAST")
    private fun executeImpl(con: Connection, forceCheckingExistence: Boolean): Int {
        if (sqlClient.isTargetTransferable) {
            Executor.validateMutationConnection(con)
        }
        if (idTuples.isEmpty()) {
            val deleteUnnecessary = nullOrDeleteUnnecessary ?: defaultDeleteUnnecessary
            if (!deleteUnnecessary) {
                return 0
            }
        }

        val path: MutationPath =
            if (reversed) {
                MutationPath
                    .root(associationType.baseProp.targetType)
                    .backFrom(associationType.baseProp)
            } else {
                MutationPath
                    .root(associationType.baseProp.declaringType)
                    .to(associationType.baseProp)
            }
        val trigger: MutationTrigger? =
            if (sqlClient.triggerType != TriggerType.BINLOG_ONLY) {
                MutationTrigger()
            } else {
                null
            }
        val affectedRowCountMap = HashMap<AffectedTable, Int>()

        val operator = MiddleTableOperator(
            sqlClient,
            con,
            sqlClient.isBatchForbidden(
                nullOrDumbBatchAcceptable ?: defaultDumbBatchAcceptable
            ),
            sqlClient.exceptionTranslator,
            sqlClient.maxCommandJoinCount,
            path,
            trigger,
            affectedRowCountMap,
            null,
            false
        )

        val checkExistence = nullOrCheckedExistence ?: defaultCheckExistence
        val deleteUnnecessary = nullOrDeleteUnnecessary ?: defaultDeleteUnnecessary
        val idPairs = IdPairs.of(
            idTuples as Collection<Tuple2<Any?, Any?>>
        )
        if (forDelete) {
            operator.delete(idPairs)
        } else {
            if (deleteUnnecessary) {
                operator.disconnectExcept(IdPairs.retain(idPairs))
            }
            if (checkExistence) {
                operator.merge(idPairs, forceCheckingExistence)
            } else {
                operator.append(idPairs)
            }
        }

        if (trigger != null) {
            trigger.submit(sqlClient, con)
        }

        var affectedRowCount = 0
        for (rowCount in affectedRowCountMap.values) {
            affectedRowCount += rowCount
        }
        return affectedRowCount
    }
}
