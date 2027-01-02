package org.babyfish.jimmer.sql

import org.babyfish.jimmer.sql.runtime.SqlConnection

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.mutation.AssociationSaveCommand
import org.babyfish.jimmer.sql.ast.tuple.Tuple2

interface Associations {

    @NewChain
    fun forConnection(con: SqlConnection): Associations

    @NewChain
    fun reverse(): Associations

    @NewChain
    fun ignoreConflict(): Associations = ignoreConflict(true)

    @NewChain
    fun ignoreConflict(ignoreConflict: Boolean): Associations

    @NewChain
    fun deleteUnnecessary(): Associations = deleteUnnecessary(true)

    @NewChain
    fun deleteUnnecessary(deleteUnnecessary: Boolean): Associations

    @NewChain
    fun setDumbBatchAcceptable(): Associations = setDumbBatchAcceptable(true)

    @NewChain
    fun setDumbBatchAcceptable(acceptable: Boolean): Associations

    fun insert(sourceId: Any?, targetId: Any?): Int =
        saveCommand(sourceId, targetId)
            .ignoreConflict(false)
            .deleteUnnecessary(false)
            .execute()

    fun insertIfAbsent(sourceId: Any?, targetId: Any?): Int =
        saveCommand(sourceId, targetId)
            .ignoreConflict(true)
            .deleteUnnecessary(false)
            .execute()

    fun replace(sourceId: Any?, targetId: Any?): Int =
        saveCommand(sourceId, targetId)
            .ignoreConflict(true)
            .deleteUnnecessary(true)
            .execute()

    fun insertAll(sourceIds: Collection<*>, targetIds: Collection<*>): Int =
        saveAllCommand(sourceIds, targetIds)
            .ignoreConflict(false)
            .deleteUnnecessary(false)
            .execute()

    fun insertAllIfAbsent(sourceIds: Collection<*>, targetIds: Collection<*>): Int =
        saveAllCommand(sourceIds, targetIds)
            .ignoreConflict(true)
            .deleteUnnecessary(false)
            .execute()

    fun replaceAll(sourceIds: Collection<*>, targetIds: Collection<*>): Int =
        saveAllCommand(sourceIds, targetIds)
            .ignoreConflict(true)
            .deleteUnnecessary(true)
            .execute()

    fun insertAll(idTuples: Collection<Tuple2<*, *>>): Int =
        saveAllCommand(idTuples)
            .ignoreConflict(false)
            .deleteUnnecessary(false)
            .execute()

    fun insertAllIfAbsent(idTuples: Collection<Tuple2<*, *>>): Int =
        saveAllCommand(idTuples)
            .ignoreConflict(true)
            .deleteUnnecessary(false)
            .execute()

    fun replaceAll(idTuples: Collection<Tuple2<*, *>>): Int =
        saveAllCommand(idTuples)
            .ignoreConflict(true)
            .deleteUnnecessary(true)
            .execute()

    fun save(sourceId: Any?, targetId: Any?): Int =
        saveCommand(sourceId, targetId).execute()

    fun saveAll(sourceIds: Collection<*>, targetIds: Collection<*>): Int =
        saveAllCommand(sourceIds, targetIds).execute()

    fun saveAll(idTuples: Collection<Tuple2<*, *>>): Int =
        saveAllCommand(idTuples).execute()

    fun saveCommand(sourceId: Any?, targetId: Any?): AssociationSaveCommand

    fun saveAllCommand(sourceIds: Collection<*>, targetIds: Collection<*>): AssociationSaveCommand

    fun saveAllCommand(idTuples: Collection<Tuple2<*, *>>): AssociationSaveCommand

    fun delete(sourceId: Any?, targetId: Any?): Int =
        deleteCommand(sourceId, targetId).execute()

    fun deleteAll(sourceIds: Collection<*>, targetIds: Collection<*>): Int =
        deleteAllCommand(sourceIds, targetIds).execute()

    fun deleteAll(idTuples: Collection<Tuple2<*, *>>): Int =
        deleteAllCommand(idTuples).execute()

    fun deleteCommand(sourceId: Any?, targetId: Any?): Executable<Int>

    fun deleteAllCommand(sourceIds: Collection<*>, targetIds: Collection<*>): Executable<Int>

    fun deleteAllCommand(idTuples: Collection<Tuple2<*, *>>): Executable<Int>
}
