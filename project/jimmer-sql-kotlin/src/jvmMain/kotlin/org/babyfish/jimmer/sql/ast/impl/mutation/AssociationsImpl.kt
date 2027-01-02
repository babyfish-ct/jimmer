package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.Associations
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.mutation.AssociationSaveCommand
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.runtime.Converters
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.Collections
import java.util.LinkedHashSet

class AssociationsImpl private constructor(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val associationType: AssociationType,
    private val reversed: Boolean,
    private val ignoreConflict: Boolean,
    private val deleteUnnecessary: Boolean,
    private val dumbBatchAcceptable: Boolean
) : Associations {

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        associationType: AssociationType
    ) : this(sqlClient, con, associationType, false, false, false, false)

    override fun forConnection(con: Connection): Associations {
        if (this.con === con) {
            return this
        }
        return AssociationsImpl(
            sqlClient,
            con,
            associationType,
            reversed,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable
        )
    }

    override fun reverse(): Associations =
        AssociationsImpl(
            sqlClient,
            con,
            associationType,
            !reversed,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable
        )

    override fun ignoreConflict(ignoreConflict: Boolean): Associations {
        if (this.ignoreConflict == ignoreConflict) {
            return this
        }
        return AssociationsImpl(
            sqlClient,
            con,
            associationType,
            reversed,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable
        )
    }

    override fun deleteUnnecessary(deleteUnnecessary: Boolean): Associations {
        if (this.deleteUnnecessary == deleteUnnecessary) {
            return this
        }
        return AssociationsImpl(
            sqlClient,
            con,
            associationType,
            reversed,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable
        )
    }

    override fun setDumbBatchAcceptable(acceptable: Boolean): Associations {
        if (this.dumbBatchAcceptable == acceptable) {
            return this
        }
        return AssociationsImpl(
            sqlClient,
            con,
            associationType,
            reversed,
            ignoreConflict,
            deleteUnnecessary,
            acceptable
        )
    }

    override fun saveCommand(sourceId: Any?, targetId: Any?): AssociationSaveCommand {
        if (sourceId is Collection<*> || targetId is Collection<*>) {
            throw IllegalArgumentException(
                "sourceId or targetId cannot be collection, do you want to call `saveAll/saveAllSaveCommand`?"
            )
        }
        return AssociationSaveCommandImpl(
            saveExecutable(Collections.singleton(Tuple2(sourceId, targetId)))
        )
    }

    override fun saveAllCommand(sourceIds: Collection<*>, targetIds: Collection<*>): AssociationSaveCommand =
        AssociationSaveCommandImpl(
            saveExecutable(cartesianProduct(sourceIds, targetIds))
        )

    override fun saveAllCommand(idTuples: Collection<Tuple2<*, *>>): AssociationSaveCommand =
        AssociationSaveCommandImpl(
            saveExecutable(idTuples)
        )

    override fun deleteCommand(sourceId: Any?, targetId: Any?): Executable<Int> {
        if (sourceId is Collection<*> || targetId is Collection<*>) {
            throw IllegalArgumentException(
                "sourceId or targetId cannot be collection, do you want to call `deleteAll/deleteAllCommand`?"
            )
        }
        return deleteExecutable(Collections.singleton(Tuple2(sourceId, targetId)))
    }

    override fun deleteAllCommand(sourceIds: Collection<*>, targetIds: Collection<*>): Executable<Int> =
        deleteExecutable(cartesianProduct(sourceIds, targetIds))

    override fun deleteAllCommand(idTuples: Collection<Tuple2<*, *>>): Executable<Int> =
        deleteExecutable(idTuples)

    private fun saveExecutable(idTuples: Collection<Tuple2<*, *>>): AssociationExecutable {
        validate(idTuples)
        return AssociationExecutable(
            sqlClient,
            con,
            associationType,
            reversed,
            false,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable,
            idTuples
        )
    }

    private fun deleteExecutable(idTuples: Collection<Tuple2<*, *>>): AssociationExecutable {
        validate(idTuples)
        return AssociationExecutable(
            sqlClient,
            con,
            associationType,
            reversed,
            true,
            ignoreConflict,
            deleteUnnecessary,
            dumbBatchAcceptable,
            idTuples
        )
    }

    private fun cartesianProduct(
        sourceIds: Collection<*>,
        targetIds: Collection<*>
    ): Collection<Tuple2<*, *>> {
        val idTuples = LinkedHashSet<Tuple2<*, *>>(
            (sourceIds.size * targetIds.size * 4 + 2) / 3
        )
        for (sourceId in sourceIds) {
            for (targetId in targetIds) {
                idTuples.add(Tuple2(sourceId, targetId))
            }
        }
        return idTuples
    }

    private fun validate(idTuples: Collection<Tuple2<*, *>>): Collection<Tuple2<*, *>> {
        var sourceIdType: Class<*> = associationType.sourceType.idProp!!.elementClass
        var targetIdType: Class<*> = associationType.targetType.idProp!!.elementClass
        if (reversed) {
            val tmp = sourceIdType
            sourceIdType = targetIdType
            targetIdType = tmp
        }
        for (idTuple in idTuples) {
            if (Converters.tryConvert(idTuple._1, sourceIdType) == null) {
                throw IllegalArgumentException(
                    "sourceId \"" +
                        idTuple._1 +
                        "\" does not match the type \"" +
                        sourceIdType.name +
                        "\""
                )
            }
            if (Converters.tryConvert(idTuple._2, targetIdType) == null) {
                throw IllegalArgumentException(
                    "targetId \"" +
                        idTuple._2 +
                        "\" does not match the type \"" +
                        targetIdType.name +
                        "\""
                )
            }
        }
        return idTuples
    }
}
