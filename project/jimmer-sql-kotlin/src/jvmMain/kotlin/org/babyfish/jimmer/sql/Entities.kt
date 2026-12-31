package org.babyfish.jimmer.sql

import org.babyfish.jimmer.View
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.mutation.*
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.sql.Connection

/**
 * To be absolutely cache friendly,
 * all query methods like "find...ById(s)" of this class ignore the global filters.
 *
 * The mentions here ignore global filters, only for aggregate root objects,
 * excluding deeper objects fetched by object fetcher.
 */
interface Entities : SaveOperations {

    @NewChain
    fun forUpdate(): Entities

    @NewChain
    fun forConnection(con: Connection?): Entities

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findById(type: Class<T>, id: Any): T?

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findOneById(type: Class<T>, id: Any): T

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findByIds(type: Class<T>, ids: Iterable<*>): List<T>

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <ID, T> findMapByIds(
        type: Class<T>,
        ids: Iterable<@JvmSuppressWildcards ID>
    ): Map<ID, T>

    fun <E> findById(fetcher: Fetcher<E>, id: Any): E?

    fun <E> findOneById(fetcher: Fetcher<E>, id: Any): E

    fun <E> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E>

    fun <ID, E> findMapByIds(
        fetcher: Fetcher<E>,
        ids: Iterable<@JvmSuppressWildcards ID>
    ): Map<ID, E>

    fun <T> findAll(type: Class<T>): List<T>

    fun <T> findAll(type: Class<T>, vararg sortedProps: TypedProp.Scalar<*, *>): List<T>

    fun <E> findAll(fetcher: Fetcher<E>, vararg sortedProps: TypedProp.Scalar<*, *>): List<E>

    fun <E> findByExample(example: Example<E>, vararg sortedProps: TypedProp.Scalar<*, *>): List<E>

    fun <E> findByExample(
        example: Example<E>,
        fetcher: Fetcher<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<E>

    fun <E : Any, V : View<E>> findExample(
        viewType: Class<V>,
        example: Example<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<V>

    fun delete(type: Class<*>, id: Any): DeleteResult =
        deleteCommand(type, id).execute()

    fun delete(type: Class<*>, id: Any, mode: DeleteMode?): DeleteResult =
        deleteCommand(type, id).setMode(mode ?: DeleteMode.PHYSICAL).execute()

    fun deleteCommand(type: Class<*>, id: Any): DeleteCommand

    fun deleteCommand(type: Class<*>, id: Any, mode: DeleteMode?): DeleteCommand =
        deleteCommand(type, id).setMode(mode ?: DeleteMode.PHYSICAL)

    fun deleteAll(type: Class<*>, ids: Iterable<*>): DeleteResult =
        deleteAllCommand(type, ids).execute()

    fun deleteAll(type: Class<*>, ids: Iterable<*>, mode: DeleteMode?): DeleteResult =
        deleteAllCommand(type, ids).setMode(mode ?: DeleteMode.PHYSICAL).execute()

    fun deleteAllCommand(type: Class<*>, ids: Iterable<*>): DeleteCommand
}
