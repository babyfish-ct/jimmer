package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.Input

interface SaveOperations : SaveCommandCreator {

    fun <E : Any> save(
        entity: E
    ): SimpleSaveResult<E> =
        saveCommand(entity)
            .execute()

    fun <E : Any> save(
        entity: E,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): SimpleSaveResult<E> =
        saveCommand(entity)
            .setMode(mode)
            .setAssociatedModeAll(associatedMode)
            .execute()

    fun <E : Any> saveEntities(
        entities: Iterable<@JvmSuppressWildcards E>
    ): BatchSaveResult<E> =
        saveEntitiesCommand(entities)
            .execute()

    fun <E : Any> saveEntities(
        entities: Iterable<@JvmSuppressWildcards E>,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): BatchSaveResult<E> =
        saveEntitiesCommand(entities)
            .setMode(mode)
            .setAssociatedModeAll(associatedMode)
            .execute()

    fun <E : Any> save(
        input: Input<E>
    ): SimpleSaveResult<E> =
        saveCommand(input)
            .execute()

    fun <E : Any> save(
        input: Input<E>,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): SimpleSaveResult<E> =
        saveCommand(input)
            .setMode(mode)
            .setAssociatedModeAll(associatedMode)
            .execute()

    fun <E : Any> saveInputs(
        inputs: Iterable<Input<E>>
    ): BatchSaveResult<E> =
        saveInputsCommand(inputs)
            .execute()

    fun <E : Any> saveInputs(
        inputs: Iterable<Input<E>>,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): BatchSaveResult<E> =
        saveInputsCommand(inputs)
            .setMode(mode)
            .setAssociatedModeAll(associatedMode)
            .execute()
}
