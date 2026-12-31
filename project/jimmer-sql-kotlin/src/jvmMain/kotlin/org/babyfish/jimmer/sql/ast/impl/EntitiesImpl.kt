package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.Input
import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.Entities
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.mutation.BatchEntitySaveCommandImpl
import org.babyfish.jimmer.sql.ast.impl.mutation.DeleteCommandImpl
import org.babyfish.jimmer.sql.ast.impl.mutation.SimpleEntitySaveCommandImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.Queries
import org.babyfish.jimmer.sql.ast.impl.table.FetcherSelectionImpl
import org.babyfish.jimmer.sql.ast.mutation.BatchEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.DeleteCommand
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.SimpleEntitySaveCommand
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.exception.EmptyResultException
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.Shapes
import org.babyfish.jimmer.sql.runtime.Converters
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.function.BiFunction
import java.util.function.Function

open class EntitiesImpl(
    sqlClient: JSqlClientImplementor,
    private val forUpdate: Boolean,
    con: Connection?,
    private val purpose: ExecutionPurpose,
    private val rootUserFiltersIgnored: Boolean
) : Entities {

    open val sqlClient: JSqlClientImplementor = sqlClient

    open val con: Connection? = con

    constructor(sqlClient: JSqlClientImplementor) :
        this(sqlClient, false, null, ExecutionPurpose.QUERY, false)

    constructor(
        sqlClient: JSqlClientImplementor,
        forUpdate: Boolean,
        con: Connection?,
        purpose: ExecutionPurpose
    ) : this(sqlClient, forUpdate, con, purpose, false)

    open fun forSqlClient(sqlClient: JSqlClientImplementor): EntitiesImpl =
        if (this.sqlClient === sqlClient) {
            this
        } else {
            EntitiesImpl(sqlClient, forUpdate, con, purpose, rootUserFiltersIgnored)
        }

    override fun forUpdate(): Entities =
        if (forUpdate) {
            this
        } else {
            EntitiesImpl(sqlClient, true, con, purpose, rootUserFiltersIgnored)
        }

    override fun forConnection(con: Connection?): Entities =
        if (this.con === con) {
            this
        } else {
            EntitiesImpl(sqlClient, forUpdate, con, purpose, rootUserFiltersIgnored)
        }

    open fun forLoader(): Entities =
        if (purpose == ExecutionPurpose.LOAD) {
            this
        } else {
            EntitiesImpl(sqlClient, forUpdate, con, ExecutionPurpose.LOAD, rootUserFiltersIgnored)
        }

    open fun forExporter(): Entities =
        if (purpose == ExecutionPurpose.EXPORT) {
            this
        } else {
            EntitiesImpl(sqlClient, forUpdate, con, ExecutionPurpose.EXPORT, rootUserFiltersIgnored)
        }

    open fun forSaveCommandFetch(reason: QueryReason): Entities {
        val newPurpose = ExecutionPurpose.command(reason)
        if (purpose is ExecutionPurpose.Command &&
            purpose.queryReason == reason &&
            rootUserFiltersIgnored
        ) {
            return this
        }
        return EntitiesImpl(sqlClient, forUpdate, con, newPurpose, true)
    }

    override fun <E> findById(type: Class<E>, id: Any): E? =
        sqlClient.connectionManager.execute(con) { c -> findById(type, id, c) }

    override fun <T> findOneById(type: Class<T>, id: Any): T {
        val result = findById(type, id)
        if (result == null) {
            throw EmptyResultException()
        }
        return result
    }

    override fun <T> findByIds(type: Class<T>, ids: Iterable<*>): List<T> =
        sqlClient.connectionManager.execute(con) { c -> findByIds(type, ids, c) }

    override fun <ID, T> findMapByIds(
        type: Class<T>,
        ids: Iterable<@JvmSuppressWildcards ID>
    ): Map<ID, T> =
        sqlClient.connectionManager.execute(con) { c -> findMapByIds(type, ids, c) }

    override fun <E> findById(fetcher: Fetcher<E>, id: Any): E? =
        sqlClient.connectionManager.execute(con) { c -> findById(fetcher, id, c) }

    override fun <E> findOneById(fetcher: Fetcher<E>, id: Any): E {
        val result = findById(fetcher, id)
        if (result == null) {
            throw EmptyResultException()
        }
        return result
    }

    override fun <E> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E> =
        sqlClient.connectionManager.execute(con) { c -> findByIds(fetcher, ids, c) }

    override fun <ID, T> findMapByIds(
        fetcher: Fetcher<T>,
        ids: Iterable<@JvmSuppressWildcards ID>
    ): Map<ID, T> =
        sqlClient.connectionManager.execute(con) { c -> findMapByIds(fetcher, ids, c) }

    private fun <T> findById(type: Class<T>, id: Any, con: Connection): T? {
        if (id is Iterable<*>) {
            throw IllegalArgumentException(
                "id cannot be collection, do you want to call 'findByIds'?"
            )
        }
        val rows = findByIds(type, null, Collections.singleton(id), con)
        return if (rows.isEmpty()) null else rows[0]
    }

    private fun <T> findByIds(type: Class<T>, ids: Iterable<*>, con: Connection): List<T> =
        findByIds(type, null, ids, con)

    @Suppress("UNCHECKED_CAST")
    private fun <ID, T> findMapByIds(
        type: Class<T>,
        ids: Iterable<ID>,
        con: Connection
    ): Map<ID, T> {
        val idPropId = immutableTypeOf(type).idProp!!.id
        val entities = findByIds(type, null, ids, con)
        val map = LinkedHashMap<ID, T>((entities.size * 4 + 2) / 3)
        for (entity in entities) {
            if (View::class.java.isAssignableFrom(type)) {
                map[(entity as View<*>).toEntity().let { (it as ImmutableSpi).__get(idPropId) } as ID] = entity
            } else {
                map[(entity as ImmutableSpi).__get(idPropId) as ID] = entity
            }
        }
        return map
    }

    private fun <E> findById(fetcher: Fetcher<E>, id: Any, con: Connection): E? {
        if (id is Iterable<*>) {
            throw IllegalArgumentException(
                "id cannot be collection, do you want to call 'findByIds'?"
            )
        }
        val rows = findByIds(fetcher.javaClass, fetcher, Collections.singleton(id), con)
        return if (rows.isEmpty()) null else rows[0]
    }

    private fun <E> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>, con: Connection): List<E> =
        findByIds(fetcher.javaClass, fetcher, ids, con)

    @Suppress("UNCHECKED_CAST")
    private fun <ID, E> findMapByIds(
        fetcher: Fetcher<E>,
        ids: Iterable<ID>,
        con: Connection
    ): Map<ID, E> {
        val type = fetcher.immutableType
        val idPropId = type.idProp!!.id
        val entities = findByIds(type.javaClass as Class<E>, fetcher, ids, con)
        val map = LinkedHashMap<ID, E>((entities.size * 4 + 2) / 3)
        for (entity in entities) {
            map[(entity as ImmutableSpi).__get(idPropId) as ID] = entity
        }
        return map
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E> findByIds(
        type: Class<E>,
        fetcher: Fetcher<E>?,
        ids: Iterable<*>,
        con: Connection
    ): List<E> {
        val distinctIds = distinctIds(ids)
        if (distinctIds.isEmpty()) {
            return Collections.emptyList()
        }

        if (View::class.java.isAssignableFrom(type)) {
            return findByIds<E>(
                DtoMetadata.of(type as Class<out View<Any>>),
                ids,
                con
            )
        }

        val immutableType = ImmutableType.get(type)
        val idClass = immutableType.idProp!!.elementClass
        for (id in distinctIds) {
            if (Converters.tryConvert(id, idClass) == null) {
                throw IllegalArgumentException(
                    "The type of \"" +
                        immutableType.idProp!! +
                        "\" must be \"" +
                        idClass.name +
                        "\", but the actual type is \"" +
                        id.javaClass.name +
                        "\""
                )
            }
        }
        val cache: Cache<Any, E>? = sqlClient.caches.getObjectCache(immutableType)
        if (cache != null) {
            val cachedEntities = cache.getAll(
                distinctIds,
                CacheEnvironment<Any, E>(
                    sqlClient,
                    con,
                    CacheLoader.objectLoader<Any, E>(
                        sqlClient,
                        con,
                        immutableType.javaClass as Class<E>
                    ),
                    true
                )
            ).values
            val entities = ArrayList<E>(cachedEntities.size)
            for (entity in cachedEntities) {
                if (entity != null) {
                    entities.add(entity)
                }
            }
            Shapes.reshape(sqlClient, con, entities, immutableType, fetcher, null)
            return entities
        }
        var query: ConfigurableRootQuery<Table<*>, E> = Queries.createQuery<E>(
            sqlClient,
            immutableType,
            purpose,
            FilterLevel.DEFAULT,
            rootUserFiltersIgnored,
            BiFunction<MutableRootQuery<Table<*>>, Table<*>, ConfigurableRootQuery<Table<*>, E>> { q, table ->
                val idProp: Expression<Any?> = table.get(immutableType.idProp!!.name)
                if (distinctIds.size == 1) {
                    q.where(idProp.eq(distinctIds.iterator().next()))
                } else {
                    q.where(idProp.`in`(distinctIds))
                }
                q.select((table as Table<E>).fetch(fetcher))
            }
        )
        if (forUpdate) {
            query = query.forUpdate(true)
        }
        return query.execute(con)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E> findByIds(
        metadata: DtoMetadata<*, *>,
        ids: Iterable<*>,
        con: Connection
    ): List<E> {
        val distinctIds = distinctIds(ids)
        if (distinctIds.isEmpty()) {
            return Collections.emptyList()
        }

        val fetcher = metadata.getFetcher()
        val converter = metadata.getConverter() as Function<*, E>
        val immutableType = fetcher.immutableType
        val idClass = immutableType.idProp!!.elementClass
        for (id in distinctIds) {
            if (Converters.tryConvert(id, idClass) == null) {
                throw IllegalArgumentException(
                    "The type of \"" +
                        immutableType.idProp!! +
                        "\" must be \"" +
                        idClass.name +
                        "\""
                )
            }
        }
        val cache: Cache<Any, E>? = sqlClient.caches.getObjectCache(immutableType)
        if (cache != null) {
            val cachedEntities = cache.getAll(
                distinctIds,
                CacheEnvironment<Any, E>(
                    sqlClient,
                    con,
                    CacheLoader.objectLoader<Any, E>(
                        sqlClient,
                        con,
                        immutableType.javaClass as Class<E>
                    ),
                    true
                )
            ).values
            val entities = ArrayList<E>(cachedEntities.size)
            for (entity in cachedEntities) {
                if (entity != null) {
                    entities.add(entity)
                }
            }
            Shapes.reshape(sqlClient, con, entities, immutableType, fetcher, converter)
            return entities
        }
        var query: ConfigurableRootQuery<Table<*>, E> = Queries.createQuery<E>(
            sqlClient,
            immutableType,
            purpose,
            FilterLevel.DEFAULT,
            rootUserFiltersIgnored,
            BiFunction { q, table ->
                val idProp: Expression<Any?> = table.get(immutableType.idProp!!.name)
                if (distinctIds.size == 1) {
                    q.where(idProp.eq(distinctIds.iterator().next()))
                } else {
                    q.where(idProp.`in`(distinctIds))
                }
                q.select(
                    FetcherSelectionImpl<E>(
                        table,
                        metadata as DtoMetadata<*, E>
                    )
                )
            }
        )
        if (forUpdate) {
            query = query.forUpdate(true)
        }
        return query.execute(con)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T> findAll(type: Class<T>): List<T> {
        if (View::class.java.isAssignableFrom(type)) {
            return find<T>(DtoMetadata.of(type as Class<out View<Any>>), null)
        }
        return find<T>(ImmutableType.get(type), null, null)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T> findAll(
        type: Class<T>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<T> {
        if (View::class.java.isAssignableFrom(type)) {
            val metadata = DtoMetadata.of(type as Class<out View<Any>>)
            return find<T>(metadata, null, *sortedProps)
        }
        return find<T>(ImmutableType.get(type), null, null, *sortedProps)
    }

    override fun <E> findAll(
        fetcher: Fetcher<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<E> =
        find(fetcher.immutableType, fetcher, null, *sortedProps)

    @Suppress("UNCHECKED_CAST")
    override fun <E> findByExample(
        example: Example<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<E> {
        val exampleImpl = example as ExampleImpl<*>
        return find<E>(exampleImpl.type(), null, exampleImpl, *sortedProps)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E> findByExample(
        example: Example<E>,
        fetcher: Fetcher<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<E> {
        val exampleImpl = example as ExampleImpl<*>
        return find<E>(exampleImpl.type(), fetcher, exampleImpl, *sortedProps)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E : Any, V : View<E>> findExample(
        viewType: Class<V>,
        example: Example<E>,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<V> =
        find<V>(DtoMetadata.of(viewType), example as ExampleImpl<E>, *sortedProps)

    private fun <E> find(
        type: ImmutableType,
        fetcher: Fetcher<E>?,
        example: ExampleImpl<*>?,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<E> {
        if (fetcher != null && fetcher.immutableType !== type) {
            throw IllegalArgumentException(
                "The type of fetcher is \"" +
                    fetcher.immutableType +
                    "\", it does not match the query root type \"" +
                    type +
                    "\""
            )
        }
        if (example != null && example.type() !== type) {
            throw IllegalArgumentException(
                "The type of example is \"" +
                    example.type() +
                    "\", it does not match the query root type \"" +
                    type +
                    "\""
            )
        }
        val query = MutableRootQueryImpl<Table<E>>(
            sqlClient,
            type,
            ExecutionPurpose.QUERY,
            FilterLevel.DEFAULT
        )
        val table = query.getTable<Table<E>>()
        if (example != null) {
            example.applyTo(query)
        }
        for (sortedProp in sortedProps) {
            if (!sortedProp.unwrap().declaringType.isAssignableFrom(type)) {
                throw IllegalArgumentException(
                    "The sorted field \"" +
                        sortedProp +
                        "\" does not belong to the type \"" +
                        type +
                        "\" or its super types"
                )
            }
            val expr: Expression<Any?> = table.get(sortedProp.unwrap().name)
            var astOrder: Order = if (sortedProp.isDesc) expr.desc() else expr.asc()
            if (sortedProp.isNullsFirst) {
                astOrder = astOrder.nullsFirst()
            }
            if (sortedProp.isNullsLast) {
                astOrder = astOrder.nullsLast()
            }
            query.orderBy(astOrder)
        }
        return query.select(
            if (fetcher != null) table.fetch(fetcher) else table
        ).execute(con)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <V> find(
        metadata: DtoMetadata<*, *>,
        example: ExampleImpl<*>?,
        vararg sortedProps: TypedProp.Scalar<*, *>
    ): List<V> {
        val fetcher = metadata.getFetcher()
        val type = fetcher.immutableType
        val query = MutableRootQueryImpl<Table<*>>(
            sqlClient,
            type,
            ExecutionPurpose.QUERY,
            FilterLevel.DEFAULT
        )
        if (example != null) {
            example.applyTo(query)
        }
        val table = query.getTable<Table<*>>()
        for (sortedProp in sortedProps) {
            if (!sortedProp.unwrap().declaringType.isAssignableFrom(type)) {
                throw IllegalArgumentException(
                    "The sorted field \"" +
                        sortedProp +
                        "\" does not belong to the type \"" +
                        type +
                        "\" or its super types"
                )
            }
            val expr: Expression<Any?> = table.get(sortedProp.unwrap().name)
            var astOrder: Order = if (sortedProp.isDesc) expr.desc() else expr.asc()
            if (sortedProp.isNullsFirst) {
                astOrder = astOrder.nullsFirst()
            }
            if (sortedProp.isNullsLast) {
                astOrder = astOrder.nullsLast()
            }
            query.orderBy(astOrder)
        }
        return query.select(
            FetcherSelectionImpl<V>(
                table,
                metadata as DtoMetadata<*, V>
            )
        ).execute(con)
    }

    override fun <E : Any> saveCommand(entity: E): SimpleEntitySaveCommand<E> {
        if (entity is Iterable<*>) {
            throw IllegalArgumentException(
                "entity cannot be collection, do you want to call `saveEntities/saveEntitiesCommand`?"
            )
        }
        if (entity is Input<*>) {
            throw IllegalArgumentException(
                "entity cannot be input, " +
                    "please call another overloaded function whose parameter is input"
            )
        }
        return SimpleEntitySaveCommandImpl(sqlClient, con, entity)
    }

    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<@JvmSuppressWildcards E>
    ): BatchEntitySaveCommand<E> {
        for (e in entities) {
            if (e is Input<*>) {
                throw IllegalArgumentException(
                    "the collection cannot contains input, " +
                        "please call another overloaded function `saveInputsCommand`"
                )
            }
        }
        return BatchEntitySaveCommandImpl(sqlClient, con, entities)
    }

    override fun deleteCommand(type: Class<*>, id: Any): DeleteCommand {
        if (id is Iterable<*>) {
            throw IllegalArgumentException(
                "`id` cannot be iterable, do you want to call `deleteAll/deleteAllCommand`?"
            )
        }
        if ((id is ImmutableSpi && id.__type().isEntity) || id is Input<*>) {
            throw IllegalArgumentException("`id` must be simple type")
        }
        return deleteAllCommand(type, Collections.singleton(id))
    }

    override fun deleteAllCommand(type: Class<*>, ids: Iterable<*>): DeleteCommand {
        for (id in ids) {
            if ((id is ImmutableSpi && id.__type().isEntity) || id is Input<*>) {
                throw IllegalArgumentException("All the elements of `ids` must be simple type")
            }
        }
        val immutableType = immutableTypeOf(type)
        return DeleteCommandImpl(sqlClient, con, immutableType, ids)
    }

    companion object {

        @Suppress("UNCHECKED_CAST")
        private fun immutableTypeOf(type: Class<*>): ImmutableType =
            if (View::class.java.isAssignableFrom(type)) {
                DtoMetadata.of(type as Class<out View<Any>>).fetcher.immutableType
            } else {
                ImmutableType.get(type)
            }

        @Suppress("UNCHECKED_CAST")
        private fun distinctIds(values: Iterable<*>?): Set<Any> {
            if (values == null) {
                return Collections.emptySet()
            }
            if (values is Set<*> && !values.contains(null)) {
                return values as Set<Any>
            }
            val set: LinkedHashSet<Any>
            if (values is Collection<*>) {
                if (values.isEmpty()) {
                    return Collections.emptySet()
                }
                if (values is Set<*> && !values.contains(null)) {
                    return values as Set<Any>
                }
                set = LinkedHashSet((values.size * 4 + 2) / 3)
            } else {
                set = LinkedHashSet()
            }
            for (value in values) {
                if (value != null) {
                    set.add(value)
                }
            }
            return set
        }
    }
}
