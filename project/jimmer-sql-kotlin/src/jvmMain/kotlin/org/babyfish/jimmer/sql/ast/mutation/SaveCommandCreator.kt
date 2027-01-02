package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.Input

interface SaveCommandCreator {

    fun <E : Any> saveCommand(entity: E): SimpleEntitySaveCommand<E>

    fun <E : Any> saveCommand(input: Input<E>): SimpleEntitySaveCommand<E> =
        saveCommand(input.toEntity())

    fun <E : Any> saveEntitiesCommand(entities: Iterable<@JvmSuppressWildcards E>): BatchEntitySaveCommand<E>

    fun <E : Any> saveInputsCommand(inputs: Iterable<Input<E>>): BatchEntitySaveCommand<E> {
        val entities = ArrayList<E>(if (inputs is Collection<*>) inputs.size else 0)
        for (input in inputs) {
            entities.add(input.toEntity())
        }
        return saveEntitiesCommand(entities)
    }
}
