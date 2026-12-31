package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.NativeSqlClientImpl
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.DeleteResult
import org.babyfish.jimmer.sql.ast.query.PageFactory
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.cache.CachesImpl
import org.babyfish.jimmer.sql.cache.UsedCache
import org.babyfish.jimmer.sql.client.SqlClientConfiguration
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.event.impl.TriggersImpl
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.KCaches
import org.babyfish.jimmer.sql.kt.KCacheDisableDsl
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KTriggers
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.KJdbcOptionsDsl
import org.babyfish.jimmer.sql.kt.*
import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.ast.mutation.impl.KBatchSaveResultImpl
import org.babyfish.jimmer.sql.kt.ast.mutation.impl.KDeleteResultImpl
import org.babyfish.jimmer.sql.kt.ast.mutation.impl.KSimpleSaveResultImpl
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.kt.filter.KFilterDsl
import org.babyfish.jimmer.sql.kt.filter.KFilters
import org.babyfish.jimmer.sql.kt.filter.SimpleKFilters
import org.babyfish.jimmer.sql.kt.impl.KCachesImpl
import org.babyfish.jimmer.sql.kt.impl.KTriggersImpl
import org.babyfish.jimmer.sql.kt.loader.KListLoader
import org.babyfish.jimmer.sql.kt.loader.KLoaders
import org.babyfish.jimmer.sql.kt.loader.KReferenceLoader
import org.babyfish.jimmer.sql.kt.loader.KValueLoader
import org.babyfish.jimmer.sql.runtime.EntityManager
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.transaction.Propagation
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

internal class NativeKQueriesImpl(private val client: NativeKSqlClientImpl) : KQueries {
    override fun <E : Any, R> forEntity(
        entityType: KClass<E>,
        block: KMutableRootQuery.ForEntity<E>.() -> KConfigurableRootQuery<KNonNullTable<E>, R>
    ): KConfigurableRootQuery<KNonNullTable<E>, R> {
        val type = ImmutableType.get(entityType)
        val inheritanceInfo = type.inheritanceInfo
        val physicalType = if (inheritanceInfo != null &&
            inheritanceInfo.strategy == org.babyfish.jimmer.sql.InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
        ) {
            inheritanceInfo.rootType
        } else {
            type
        }
        val root = NativeTableCore(null, type, "tb_1_", false, true, physicalType = physicalType)
        val scope = NativeQueryScope(client.runtime, root)
        root.scope = scope
        scope.aliasCounter = 1
        val query = NativeEntityRootQueryImpl<E>(client.runtime, scope, root)
        val info = type.inheritanceInfo
        if (type.isEntity && info != null && info.rootType !== type) {
            val discriminator = type.props[info.discriminatorProp.name] ?: info.discriminatorProp
            val candidates = linkedSetOf(type)
            candidates.addAll(type.allDerivedTypes.filter { it.isInstantiable })
            val values = candidates.mapNotNull { it.discriminatorValue }.distinct()
            if (values.isNotEmpty()) {
                val columnNode = root.columnNode(discriminator)
                val predicate = if (values.size == 1) {
                    org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                        columnNode,
                        org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                        org.babyfish.jimmer.sql.ast.expr.ConstantExpression(values[0])
                    )
                } else {
                    @Suppress("UNCHECKED_CAST")
                    org.babyfish.jimmer.sql.ast.expr.InPredicate(
                        columnNode as org.babyfish.jimmer.sql.ast.expr.ExpressionNode<Any?>,
                        values.map { org.babyfish.jimmer.sql.ast.expr.ConstantExpression(it) }
                    )
                }
                query.where(
                    org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression(predicate)
                )
            }
        }
        return query.block()
    }

    override fun <S : Any, T : Any, R> forReference(
        prop: KProperty1<S, T?>,
        block: KMutableRootQuery<KNonNullTable<Association<S, T>>>.() -> KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R>
    ): KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R> =
        forAssociation(org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block)

    override fun <S : Any, T : Any, R> forList(
        prop: KProperty1<S, List<T>>,
        block: KMutableRootQuery<KNonNullTable<Association<S, T>>>.() -> KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R>
    ): KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R> =
        forAssociation(org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), block)

    private fun <S : Any, T : Any, R> forAssociation(
        immutableProp: org.babyfish.jimmer.meta.ImmutableProp,
        block: KMutableRootQuery<KNonNullTable<Association<S, T>>>.() -> KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R>
    ): KConfigurableRootQuery<KNonNullTable<Association<S, T>>, R> {
        val metadata = NativeAssociationMetadata.of(immutableProp)
        val associationType = NativeAssociationType(metadata)
        val root = NativeTableCore(null, associationType, "tb_1_", false, true)
        val scope = NativeQueryScope(client.runtime, root)
        root.scope = scope
        scope.aliasCounter = 1
        val table = NativeNonNullTable<Association<S, T>>(root)
        val query = NativeMutableRootQueryImpl<KNonNullTable<Association<S, T>>>(
            client.runtime, scope, root, table
        )
        return query.block()
    }
}

private class NativeDeleteCommandDsl(
    private val delete: NativeDeleteImpl<Any>
) : KDeleteCommandDsl {
    override fun setMode(mode: org.babyfish.jimmer.sql.ast.mutation.DeleteMode) {
        delete.setMode(mode)
    }
    override fun setTypeMatchMode(mode: org.babyfish.jimmer.sql.ast.TypeMatchMode) {}
    override fun setDissociateAction(prop: KProperty1<*, *>, action: org.babyfish.jimmer.sql.DissociateAction) {
        delete.setDissociateAction(org.babyfish.jimmer.meta.immutablePropOfKProperty(prop), action)
    }
    override fun setDumbBatchAcceptable(acceptable: Boolean) {}
    override fun setTransactionRequired(required: Boolean) {}
}

internal class NativeKEntitiesImpl(
    private val client: NativeKSqlClientImpl,
    private val defaultConnection: SqlConnection? = null
) : KEntities {

    override fun forUpdate(): KEntities = this
    override fun forConnection(con: SqlConnection?): KEntities =
        NativeKEntitiesImpl(client, con)

    private fun <E : Any> baseQuery(
        type: KClass<E>,
        fetcher: Fetcher<E>? = null,
        configure: KMutableRootQuery.ForEntity<E>.() -> Unit = {}
    ): KConfigurableRootQuery<KNonNullTable<E>, E> =
        client.createQuery(type) {
            configure()
            select(if (fetcher == null) table else table.fetch(fetcher))
        }

    @Suppress("UNCHECKED_CAST")
    private fun <E : Any> loadByIdsWithCache(
        type: KClass<E>,
        ids: Collection<*>,
        fetcher: Fetcher<E>?,
        con: SqlConnection?
    ): List<E> {
        if (fetcher != null || ids.isEmpty()) {
            return queryByIds(type, ids, fetcher).execute(con)
        }
        val immutableType = ImmutableType.get(type)
        val cache = client.rawCaches.getObjectCache<Any, Any>(immutableType)
            ?: return queryByIds(type, ids, null).execute(con)
        val idList = ids.map { it as Any }.distinct()
        fun withConnection(connection: SqlConnection): Map<Any, Any> {
            val loader = CacheLoader<Any, Any> { keys ->
                val loaded = queryByIds(type, keys.toList(), null).execute(connection)
                val map = linkedMapOf<Any, Any>()
                for (entity in loaded) {
                    val spi = entity as? org.babyfish.jimmer.runtime.ImmutableSpi ?: continue
                    if (spi.__isLoaded(immutableType.idProp.id)) {
                        map[spi.__get(immutableType.idProp.id) as Any] = entity
                    }
                }
                map
            }
            val env = CacheEnvironment<Any, Any>(
                client.javaClient,
                connection,
                loader,
                false
            )
            return cache.getAll(idList, env)
        }
        val values = if (con != null) {
            withConnection(con)
        } else {
            client.runtime.useConnection(null) { db ->
                withConnection(db)
            }
        }
        return idList.mapNotNull { values[it] as? E }
    }

    private fun <E : Any> queryByIds(
        type: KClass<E>,
        ids: Collection<*>,
        fetcher: Fetcher<E>? = null
    ): KConfigurableRootQuery<KNonNullTable<E>, E> = client.createQuery(type) {
        val anyIds = ids.map { it as Any }
        if (anyIds.isEmpty()) {
            where(value(false))
        } else {
            val core = (table as NativeNonNullTable<E>).core
            val idProp = core.immutableType.idProp
            val node = NativeColumnNode<Any>(core, idProp, nativeColumnName(idProp))
            where(NativeNonNullKExpression<Boolean>(
                org.babyfish.jimmer.sql.ast.expr.InPredicate(
                    node,
                    anyIds.map { org.babyfish.jimmer.sql.ast.expr.ConstantExpression(it) }
                )
            ))
        }
        select(if (fetcher == null) table else table.fetch(fetcher))
    }

    private fun dtoMetadataOf(type: KClass<*>): org.babyfish.jimmer.sql.fetcher.DtoMetadata<Any, Any>? {
        if (ImmutableType.tryGet(type) != null) return null
        return try {
            @Suppress("UNCHECKED_CAST")
            org.babyfish.jimmer.sql.fetcher.DtoMetadata.of<Any, Any>(type as KClass<Any>)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> findById(type: KClass<T>, id: Any): T? {
        val metadata = dtoMetadataOf(type)
        if (metadata != null) {
            val entityType = metadata.fetcher.immutableType.kotlinClass as KClass<Any>
            return queryByIds(entityType, listOf(id), metadata.fetcher)
                .execute(defaultConnection)
                .firstOrNull()
                ?.let { metadata.converter.apply(it) as T }
        }
        return loadByIdsWithCache(type, listOf(id), null, defaultConnection).firstOrNull()
    }

    override fun <T : Any> findOneById(type: KClass<T>, id: Any): T =
        findById(type, id) ?: throw org.babyfish.jimmer.sql.exception.EmptyResultException()

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> findByIds(type: KClass<T>, ids: Iterable<*>): List<T> {
        val metadata = dtoMetadataOf(type)
        if (metadata != null) {
            val entityType = metadata.fetcher.immutableType.kotlinClass as KClass<Any>
            return queryByIds(entityType, ids.toList(), metadata.fetcher)
                .execute(defaultConnection)
                .map { metadata.converter.apply(it) as T }
        }
        return loadByIdsWithCache(type, ids.toList(), null, defaultConnection)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <ID, T : Any> findMapByIds(type: KClass<T>, ids: Iterable<ID>): Map<ID, T> {
        val idList = ids.toList()
        val idSet = idList.toSet()
        val result = linkedMapOf<ID, T>()
        for (entity in loadByIdsWithCache(type, idList, null, defaultConnection)) {
            val immutableType = ImmutableType.get(type)
            val id = (entity as org.babyfish.jimmer.runtime.ImmutableSpi).__get(immutableType.idProp.id)
            if (id in idSet) result[id as ID] = entity
        }
        return result
    }

    override fun <E : Any> findById(fetcher: Fetcher<E>, id: Any): E? {
        @Suppress("UNCHECKED_CAST")
        val type = fetcher.immutableType.kotlinClass as KClass<E>
        return queryByIds(type, listOf(id), fetcher).execute(defaultConnection).firstOrNull()
    }

    override fun <E : Any> findOneById(fetcher: Fetcher<E>, id: Any): E =
        findById(fetcher, id) ?: throw org.babyfish.jimmer.sql.exception.EmptyResultException()

    override fun <E : Any> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E> {
        @Suppress("UNCHECKED_CAST")
        val type = fetcher.immutableType.kotlinClass as KClass<E>
        return queryByIds(type, ids.toList(), fetcher).execute(defaultConnection)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <ID, E : Any> findMapByIds(fetcher: Fetcher<E>, ids: Iterable<ID>): Map<ID, E> {
        val idList = ids.toList()
        val idSet = idList.toSet()
        val type = fetcher.immutableType.kotlinClass as KClass<E>
        val result = linkedMapOf<ID, E>()
        for (entity in queryByIds(type, idList, fetcher).execute(defaultConnection)) {
            val immType = fetcher.immutableType
            val id = (entity as org.babyfish.jimmer.runtime.ImmutableSpi).__get(immType.idProp.id)
            if (id in idSet) result[id as ID] = entity
        }
        return result
    }

    override fun <T : Any> findAll(type: KClass<T>): List<T> = findAll(type, null)

    override fun <T : Any> findAll(type: KClass<T>, block: (SortDsl<T>.() -> Unit)?): List<T> {
        val sortDsl = SortDsl<T>()
        block?.invoke(sortDsl)
        return client.createQuery(type) {
            if (sortDsl.orders.isNotEmpty()) orderBy(sortDsl.orders.map { it as Order? })
            select(table)
        }.execute(defaultConnection)
    }

    override fun <E : Any, V : View<E>> findAllViews(view: KClass<V>, block: (SortDsl<E>.() -> Unit)?): List<V> {
        @Suppress("UNCHECKED_CAST")
        val metadata = DtoMetadata.of<E, V>(view)
        return findAll(metadata.fetcher, block).map { metadata.converter.apply(it) }
    }

    override fun <E : Any> findAll(fetcher: Fetcher<E>, block: (SortDsl<E>.() -> Unit)?): List<E> {
        @Suppress("UNCHECKED_CAST")
        val type = fetcher.immutableType.kotlinClass as KClass<E>
        val sortDsl = SortDsl<E>()
        block?.invoke(sortDsl)
        return client.createQuery(type) {
            if (sortDsl.orders.isNotEmpty()) orderBy(sortDsl.orders.map { it as Order? })
            select(table.fetch(fetcher))
        }.execute(defaultConnection)
    }

    override fun <E : Any, V : View<E>> findAllViews(
        metadata: DtoMetadata<E, V>,
        block: (SortDsl<E>.() -> Unit)?
    ): List<V> = findAll(metadata.fetcher, block).map { metadata.converter.apply(it) }

    @Suppress("UNCHECKED_CAST")
    override fun <E : Any> findByExample(
        example: KExample<E>,
        fetcher: Fetcher<E>?,
        block: (SortDsl<E>.() -> Unit)?
    ): List<E> {
        val type = example.type
        @Suppress("UNCHECKED_CAST")
        val kClass = type.kotlinClass as KClass<E>
        val sortDsl = SortDsl<E>()
        block?.invoke(sortDsl)
        return client.createQuery(kClass) {
            if (sortDsl.orders.isNotEmpty()) orderBy(sortDsl.orders.map { it as Order? })
            val spi = example.exampleSpi
            for (prop in type.props.values) {
                if (!spi.__isLoaded(prop.id)) continue
                val isScalar = prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR ||
                    prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR_LIST
                val isReference = prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE
                if (!isScalar && !isReference) continue
                if (isNativeIdViewProp(prop)) continue
                val raw = spi.__get(prop.id)
                val value: Any? = if (isReference) {
                    (raw as? org.babyfish.jimmer.runtime.ImmutableSpi)?.let { target ->
                        val idProp = prop.targetType.idProp
                        if (target.__isLoaded(idProp.id)) target.__get(idProp.id) else null
                    }
                } else raw
                val data = example.examplePropDataMap[prop]
                val matchMode = data?.matchMode ?: example.exampleMatchMode
                when (value) {
                    null -> if (matchMode == KExample.MatchMode.NULLABLE) {
                        val expr = if (isReference) table.getAssociatedId<Any>(prop) else table.get<Any>(prop)
                        where(expr.isNull())
                    }
                    is String -> {
                        val expr = if (isReference) table.getAssociatedId<Any>(prop) else table.get<Any>(prop)
                        val str = if (data?.trim ?: example.exampleTrim) value.trim() else value
                        if (!(str.isEmpty() && matchMode == KExample.MatchMode.NOT_EMPTY)) {
                            val stringExpr = expr as KExpression<String>
                            val mode = data?.likeMode ?: org.babyfish.jimmer.sql.ast.LikeMode.EXACT
                            val pred = when {
                                data?.insensitive == true -> stringExpr.ilike(str, mode)
                                mode != org.babyfish.jimmer.sql.ast.LikeMode.EXACT -> stringExpr.like(str, mode)
                                else -> stringExpr eq str
                            }
                            where(pred)
                        }
                    }
                    is Number -> {
                        if (!(value.toInt() == 0 && data?.ignoredZero == true)) {
                            val expr = if (isReference) table.getAssociatedId<Any>(prop) else table.get<Any>(prop)
                            where(expr eq value)
                        }
                    }
                    else -> {
                        val expr = if (isReference) table.getAssociatedId<Any>(prop) else table.get<Any>(prop)
                        where(expr eq value)
                    }
                }
            }
            select(if (fetcher == null) table else table.fetch(fetcher))
        }.execute(defaultConnection)
    }

    override fun <E : Any, V : View<E>> findByExample(
        viewType: KClass<V>,
        example: KExample<E>,
        block: (SortDsl<E>.() -> Unit)?
    ): List<V> {
        val metadata = DtoMetadata.of<E, V>(viewType)
        return findByExample(metadata, example, block)
    }

    override fun <E : Any, V : View<E>> findByExample(
        metadata: DtoMetadata<E, V>,
        example: KExample<E>,
        block: (SortDsl<E>.() -> Unit)?
    ): List<V> = findByExample(example, metadata.fetcher, block).map { metadata.converter.apply(it) }

    override fun delete(type: KClass<*>, id: Any, con: SqlConnection?, block: (KDeleteCommandDsl.() -> Unit)?): KDeleteResult {
        val immutableType = ImmutableType.get(type)
        val root = NativeTableCore(null, immutableType, "tb_1_", false)
        val update = NativeDeleteImpl<Any>(client.runtime, immutableType, NativeNonNullTable(root))
        val core = update.table as NativeNonNullTable<Any>
        update.where(NativeNonNullKExpression<Boolean>(
            org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                NativeColumnNode<Any>(core.core, immutableType.idProp, nativeColumnName(immutableType.idProp)),
                org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                org.babyfish.jimmer.sql.ast.expr.ConstantExpression(id)
            )
        ))
        block?.invoke(NativeDeleteCommandDsl(update))
        val affected = update.executeDeleteResult(con ?: defaultConnection)
        return KDeleteResultImpl(DeleteResult(affected))
    }

    override fun deleteAll(type: KClass<*>, ids: Iterable<*>, con: SqlConnection?, block: (KDeleteCommandDsl.() -> Unit)?): KDeleteResult {
        val immutableType = ImmutableType.get(type)
        val root = NativeTableCore(null, immutableType, "tb_1_", false)
        val update = NativeDeleteImpl<Any>(client.runtime, immutableType, NativeNonNullTable(root))
        val idList = ids.map { it as Any }
        if (idList.isNotEmpty()) {
            val pred = org.babyfish.jimmer.sql.ast.expr.InPredicate(
                NativeColumnNode<Any>(root, immutableType.idProp, nativeColumnName(immutableType.idProp)),
                idList.map { org.babyfish.jimmer.sql.ast.expr.ConstantExpression(it) }
            )
            update.where(NativeNonNullKExpression<Boolean>(pred))
        }
        block?.invoke(NativeDeleteCommandDsl(update))
        val affected = if (idList.isEmpty()) {
            mapOf(AffectedTable.of(immutableType) to 0)
        } else {
            update.executeDeleteResult(con ?: defaultConnection)
        }
        return KDeleteResultImpl(DeleteResult(affected))
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E : Any> saveCommand(entity: E, block: (KSaveCommandDsl.() -> Unit)?): KSimpleEntitySaveCommand<E> {
        val cmd = NativeSaveCommandImpl(client, entity, defaultConnection)
        block?.invoke(cmd)
        return cmd
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<E>,
        block: (KSaveCommandDsl.() -> Unit)?
    ): KBatchEntitySaveCommand<E> {
        val cmd = NativeBatchSaveCommandImpl(client, entities, defaultConnection)
        block?.invoke(cmd)
        return cmd
    }
}


internal class NativeKSqlClientImpl(
    override val javaClient: NativeSqlClientImpl,
    val runtime: NativeRuntime,
    private val filtersManager: SimpleKFilters = SimpleKFilters(),
    private val triggersImpl: TriggersImpl = TriggersImpl(
        javaClient.configuration.triggerType == org.babyfish.jimmer.sql.event.TriggerType.TRANSACTION_ONLY
    ),
    val sqlExecutor: Executor? = null
) : KSqlClient {

    init {
        runtime.ksqlClient = this
        runtime.filtersManager = filtersManager
        runtime.triggers = triggersImpl
        javaClient.attachedKSqlClient = this
        try {
            triggersImpl.initialize(javaClient)
        } catch (_: IllegalStateException) {
            // Reused triggers from a cloned client are already initialized.
        }
    }

    val saveEngine = NativeSaveEngine(runtime)

    internal val rawCaches: Caches by lazy {
        val configuration = runtime.configuration
        val baseConfig = configuration.cacheConfig
            ?: configuration.cacheFactory?.let {
                org.babyfish.jimmer.sql.cache.CacheConfig().setCacheFactory(it)
            }
        if (baseConfig == null) {
            CachesImpl(
                triggersImpl,
                emptyMap<ImmutableType, Cache<*, *>?>(),
                emptyMap<org.babyfish.jimmer.meta.ImmutableProp, Cache<*, *>?>(),
                null,
                null
            )
        } else {
            baseConfig.build(
                configuration.microServiceName,
                { microServiceName -> entityManager.getAllTypes(microServiceName) },
                triggersImpl,
                { types -> types },
                object : org.babyfish.jimmer.json.JsonCodec {}
            ).also { caches ->
                installResolverCacheInvalidations(caches as CachesImpl)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun installResolverCacheInvalidations(caches: CachesImpl) {
        for ((prop, usedCache) in caches.propCacheMap) {
            val cache = usedCache ?: continue
            if (prop.transientResolverFactory == null) continue
            val resolver = runtime.transientResolver(prop) ?: continue
            fun deleteAffected(ids: Collection<*>?, reason: Any?) {
                if (ids.isNullOrEmpty()) return
                val keys = ids.filterNotNull()
                if (keys.isNotEmpty()) {
                    (cache as UsedCache<Any, Any?>).deleteAll(keys, reason)
                }
            }
            triggersImpl.addEntityListener { event: EntityEvent<Any?> ->
                if ((event.connection != null) == triggersImpl.isTransaction) {
                    deleteAffected(resolver.getAffectedSourceIds(event), event.reason)
                }
            }
            triggersImpl.addAssociationListener { event: AssociationEvent ->
                if ((event.connection != null) == triggersImpl.isTransaction) {
                    deleteAffected(resolver.getAffectedSourceIds(event), event.reason)
                }
            }
        }
    }
    private val cachesImpl: CachesImpl
        get() = rawCaches as CachesImpl

    override val queries: KQueries = NativeKQueriesImpl(this)
    override val entities: KEntities = NativeKEntitiesImpl(this)
    override val caches: KCaches by lazy { KCachesImpl(rawCaches) }
    override val triggers: KTriggers = KTriggersImpl(triggersImpl)
    override fun getTriggers(transaction: Boolean): KTriggers = KTriggersImpl(TriggersImpl(transaction))
    override val filters: KFilters = filtersManager
    override val loaders: KLoaders = NativeKLoadersImpl(this)
    override val entityManager: EntityManager = EntityManager(
        ImmutableType.registeredTypes().filter { it.isEntity }.map { it.kotlinClass }
    )
    override val binLog: BinLog = object : BinLog {
        override fun accept(tableName: String, oldData: Node?, newData: Node?) {}
        override fun accept(tableName: String, oldData: Node?, newData: Node?, reason: String?) {}
    }

    override fun <E : Any> saveCommand(
        entity: E,
        block: (KSaveCommandDsl.() -> Unit)?
    ): KSimpleEntitySaveCommand<E> = entities.saveCommand(entity, block)

    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<E>,
        block: (KSaveCommandDsl.() -> Unit)?
    ): KBatchEntitySaveCommand<E> = this.entities.saveEntitiesCommand(entities, block)

    override fun getAssociations(prop: KProperty1<*, *>): KAssociations = NativeAssociationsImpl(this, prop)

    override fun caches(block: KCacheDisableDsl.() -> Unit): KSqlClient {
        val cfg = CacheDisableConfig()
        KCacheDisableDsl(cfg).block()
        return this
    }

    override fun filters(block: KFilterDsl.() -> Unit): KSqlClient {
        KFilterDsl(filtersManager).block()
        return this
    }

    override fun disableSlaveConnectionManager(): KSqlClient = this

    override fun executor(executor: Executor?): KSqlClient =
        NativeKSqlClientImpl(
            javaClient,
            NativeRuntime(javaClient.configuration, executor),
            filtersManager,
            triggersImpl,
            executor
        )

    override fun <R> transaction(propagation: Propagation, block: () -> R): R =
        runtime.executeInTransaction(block)

    override fun validateDatabase(): org.babyfish.jimmer.sql.exception.DatabaseValidationException? = null


    override fun <B : KPropsLike, R> createQuery(
        symbol: KBaseTableSymbol<B>,
        block: KMutableRootQuery<B>.() -> KConfigurableRootQuery<B, R>
    ): KConfigurableRootQuery<B, R> {
        val source = NativeBaseQueryRegistry.find(symbol.baseTable)
            ?: throw IllegalStateException("The table symbol is not produced by a native base query")
        val outerAlias = "tb_1_"
        val outer = buildOuterBaseTable(source, outerAlias)
        val rootCore = outer.cores.firstOrNull() ?: NativeTableCore(
            null,
            source.state.rootTable.immutableType,
            outerAlias,
            false,
            true
        )
        if (rootCore.scope == null) {
            val scope = NativeQueryScope(runtime, rootCore)
            rootCore.scope = scope
            scope.aliasCounter = 1
            for (core in outer.cores) {
                core.scope = scope
            }
        }
        @Suppress("UNCHECKED_CAST")
        val table = outer.table as B
        val query = NativeMutableRootQueryImpl<B>(
            runtime,
            rootCore.scope!!,
            rootCore,
            table,
            source
        )
        return query.block()
    }

    override fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        block: KMutableBaseQuery<E>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> {
        val type = ImmutableType.get(entityType)
        val root = NativeTableCore(null, type, "tb_2_", false, true)
        val scope = NativeQueryScope(runtime, root)
        root.scope = scope
        scope.aliasCounter = 2
        val builder = NativeBaseQueryBuilder<E>(runtime, scope, root)
        return builder.block()
    }

    override fun <B : KPropsLike> createBaseQuery(
        block: KMutableStaticBaseQuery.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> = NativeStaticBaseQueryBuilder(runtime).block()

    override fun <S : Any, T : Any, B : KPropsLike> createBaseQueryForReference(
        prop: KProperty1<S, T?>,
        block: KMutableBaseQuery<Association<S, T>>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> = createAssociationBaseQuery(prop, block)

    override fun <S : Any, T : Any, B : KPropsLike> createBaseQueryForList(
        prop: KProperty1<S, List<T>>,
        block: KMutableBaseQuery<Association<S, T>>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> = createAssociationBaseQuery(prop, block)

    private fun <S : Any, T : Any, B : KPropsLike> createAssociationBaseQuery(
        prop: KProperty1<S, *>,
        block: KMutableBaseQuery<Association<S, T>>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> {
        val immutableProp = org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
        val metadata = NativeAssociationMetadata.of(immutableProp)
        val associationType = NativeAssociationType(metadata)
        val root = NativeTableCore(null, associationType, "tb_2_", false, true)
        val scope = NativeQueryScope(runtime, root)
        root.scope = scope
        scope.aliasCounter = 2
        val builder = NativeBaseQueryBuilder<Association<S, T>>(
            runtime, scope, root, NativeNonNullTable(root)
        )
        return builder.block()
    }

    override fun <B : KPropsLike, R : KPropsLike> createBaseQuery(
        symbol: KBaseTableSymbol<B>,
        block: KMutableBaseTableQuery<B>.() -> KConfigurableBaseQuery<R>
    ): KConfigurableBaseQuery<R> {
        val source = NativeBaseQueryRegistry.find(symbol.baseTable)
            ?: throw IllegalStateException("The table symbol is not produced by a native base query")
        val outerAlias = "tb_2_"
        val outer = buildOuterBaseTable(source, outerAlias)
        val rootCore = outer.cores.firstOrNull() ?: NativeTableCore(
            null,
            source.state.rootTable.immutableType,
            outerAlias,
            false,
            true
        )
        val scope = NativeQueryScope(runtime, rootCore)
        rootCore.scope = scope
        scope.aliasCounter = 2
        for (core in outer.cores) {
            core.scope = scope
        }
        @Suppress("UNCHECKED_CAST")
        val table = outer.table as B
        val builder = NativeBaseTableQueryBuilder<B>(
            runtime,
            source,
            scope,
            rootCore,
            table
        )
        return builder.block()
    }

    override fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        recursiveRef: KRecursiveRef<B>,
        joinBlock: KPropsWeakJoinFun<KNonNullTable<E>, B>,
        block: KMutableRecursiveBaseQuery<E, B>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> {
        @Suppress("UNCHECKED_CAST")
        val recursiveTable = NativeRecursiveRefRegistry.find(recursiveRef.javaRef) as? B
            ?: throw IllegalStateException("Unknown recursive reference")
        val type = ImmutableType.get(entityType)
        val root = NativeTableCore(null, type, "tb_3_", false, true)
        val scope = NativeQueryScope(runtime, root)
        root.scope = scope
        scope.aliasCounter = 3
        val builder = NativeRecursiveBaseQueryBuilder<E, B>(runtime, scope, root, recursiveTable)
        val sourceTable = NativeNonNullTable<E>(root)
        val context = object : KPropsWeakJoinFunContext<KNonNullTable<E>, B> {
            override val source: KNonNullTable<E> = sourceTable
            override val target: B = recursiveTable
            override val sourceSubQueries: org.babyfish.jimmer.sql.kt.KSubQueries<KNonNullTable<E>> =
                NativeSubQueries(runtime, sourceTable)
            override val sourceWildSubQueries: org.babyfish.jimmer.sql.kt.KWildSubQueries<KNonNullTable<E>> =
                NativeWildSubQueries(runtime, sourceTable)
            override val targetSubQueries: org.babyfish.jimmer.sql.kt.KSubQueries<B> =
                NativeSubQueries(runtime, recursiveTable)
            override val targetWildSubQueries: org.babyfish.jimmer.sql.kt.KWildSubQueries<B> =
                NativeWildSubQueries(runtime, recursiveTable)
        }
        val predicate = with(joinBlock) { context.on() }.nativeNode as org.babyfish.jimmer.sql.ast.expr.PredicateNode
        val result = builder.block()
        if (result is NativeConfigurableBaseQuery<*>) {
            result.recursiveJoinCondition = predicate
        }
        return result
    }

    override fun <E : Any, B : KPropsLike> createBaseQuery(
        entityType: KClass<E>,
        recursiveRef: KRecursiveRef<B>,
        weakJoinType: KClass<out KPropsWeakJoin<KNonNullTable<E>, B>>,
        block: KMutableRecursiveBaseQuery<E, B>.() -> KConfigurableBaseQuery<B>
    ): KConfigurableBaseQuery<B> = throw UnsupportedOperationException("Native recursive base query is not implemented")

    override fun <E : Any> createUpdate(
        entityType: KClass<E>,
        block: KMutableUpdate<E>.() -> Unit
    ): KExecutable<Int> {
        val type = ImmutableType.get(entityType)
        val inheritanceInfo = type.inheritanceInfo
        val physicalType = if (inheritanceInfo != null &&
            inheritanceInfo.strategy == org.babyfish.jimmer.sql.InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
        ) {
            inheritanceInfo.rootType
        } else {
            type
        }
        val root = NativeTableCore(null, type, "tb_1_", false, physicalType = physicalType)
        val update = NativeUpdateImpl<E>(runtime, type, NativeNonNullTable(root))
        update.block()
        return object : KExecutable<Int> {
            override fun execute(con: SqlConnection?): Int = update.executeUpdate(con)
        }
    }

    override fun <E : Any, R> createUpdateReturning(
        entityType: KClass<E>,
        block: KMutableUpdateReturning<E>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> {
        val type = ImmutableType.get(entityType)
        val root = NativeTableCore(null, type, "tb_1_", false)
        val update = NativeUpdateReturningImpl<E>(runtime, type, NativeNonNullTable(root))
        return update.block()
    }

    override fun <E : Any> createDelete(
        entityType: KClass<E>,
        block: KMutableDelete<E>.() -> Unit
    ): KExecutable<Int> {
        val type = ImmutableType.get(entityType)
        val inheritanceInfo = type.inheritanceInfo
        val physicalType = if (inheritanceInfo != null &&
            inheritanceInfo.strategy == org.babyfish.jimmer.sql.InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
        ) {
            inheritanceInfo.rootType
        } else {
            type
        }
        val root = NativeTableCore(null, type, "tb_1_", false, physicalType = physicalType)
        val delete = NativeDeleteImpl<E>(runtime, type, NativeNonNullTable(root))
        delete.block()
        return object : KExecutable<Int> {
            override fun execute(con: SqlConnection?): Int = delete.executeDelete(con)
        }
    }

    override fun <E : Any, B : KPropsLike> createInsert(
        entityType: KClass<E>, source: KBaseTableSymbol<B>, block: KMutableInsert<E, B>.() -> Unit
    ): KExecutable<Int> {
        val command = NativeInsertCommand<E, B>(
            runtime, ImmutableType.get(entityType), source.baseTable, targetTable(entityType)
        )
        command.block()
        return object : KExecutable<Int> {
            override fun execute(con: SqlConnection?): Int = command.execute(con)
        }
    }

    override fun <E : Any, B : KPropsLike, R> createInsertReturning(
        entityType: KClass<E>, source: KBaseTableSymbol<B>, block: KMutableInsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> {
        val command = NativeInsertReturningCommand<E, B>(
            runtime, ImmutableType.get(entityType), source.baseTable, targetTable(entityType)
        )
        return command.block()
    }

    override fun <S : Any, T : Any, B : KPropsLike> createInsertForReference(
        prop: KProperty1<S, T?>, source: KBaseTableSymbol<B>, block: KMutableInsert<Association<S, T>, B>.() -> Unit
    ): KExecutable<Int> = createAssociationInsert(prop, source, block)

    override fun <S : Any, T : Any, B : KPropsLike, R> createInsertReturningForReference(
        prop: KProperty1<S, T?>, source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<Association<S, T>, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> = createAssociationInsertReturning(prop, source, block)

    override fun <S : Any, T : Any, B : KPropsLike> createInsertForList(
        prop: KProperty1<S, List<T>>, source: KBaseTableSymbol<B>, block: KMutableInsert<Association<S, T>, B>.() -> Unit
    ): KExecutable<Int> = createAssociationInsert(prop, source, block)

    override fun <S : Any, T : Any, B : KPropsLike, R> createInsertReturningForList(
        prop: KProperty1<S, List<T>>, source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<Association<S, T>, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> = createAssociationInsertReturning(prop, source, block)

    private fun <S : Any, T : Any, B : KPropsLike> associationTarget(
        prop: KProperty1<S, *>
    ): NativeNonNullTable<Association<S, T>> {
        val immutableProp = org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
        val metadata = NativeAssociationMetadata.of(immutableProp)
        val associationType = NativeAssociationType(metadata)
        val root = NativeTableCore(null, associationType, "T", false)
        return NativeNonNullTable(root)
    }

    private fun <S : Any, T : Any, B : KPropsLike> createAssociationInsert(
        prop: KProperty1<S, *>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsert<Association<S, T>, B>.() -> Unit
    ): KExecutable<Int> {
        val table = associationTarget<S, T, B>(prop)
        val metadata = (table.core.immutableType as NativeAssociationType).metadata
        val command = NativeInsertCommand<Association<S, T>, B>(
            runtime, table.core.immutableType, source.baseTable, table
        )
        command.block()
        return object : KExecutable<Int> {
            override fun execute(con: SqlConnection?): Int = command.execute(con)
        }
    }

    private fun <S : Any, T : Any, B : KPropsLike, R> createAssociationInsertReturning(
        prop: KProperty1<S, *>,
        source: KBaseTableSymbol<B>,
        block: KMutableInsertReturning<Association<S, T>, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> {
        val table = associationTarget<S, T, B>(prop)
        val command = NativeInsertReturningCommand<Association<S, T>, B>(
            runtime, table.core.immutableType, source.baseTable, table
        )
        return command.block()
    }

    override fun <E : Any, B : KPropsLike> createUpsert(
        entityType: KClass<E>, source: KBaseTableSymbol<B>, block: KMutableUpsert<E, B>.() -> Unit
    ): KExecutable<Int> {
        val command = NativeUpsertCommand<E, B>(
            runtime, ImmutableType.get(entityType), source.baseTable, targetTable(entityType)
        )
        command.block()
        return object : KExecutable<Int> {
            override fun execute(con: SqlConnection?): Int = command.execute(con)
        }
    }

    override fun <E : Any, B : KPropsLike, R> createUpsertReturning(
        entityType: KClass<E>, source: KBaseTableSymbol<B>, block: KMutableUpsertReturning<E, B>.() -> KSelectionExecutable<R>
    ): KSelectionExecutable<R> {
        val command = NativeUpsertReturningCommand<E, B>(
            runtime, ImmutableType.get(entityType), source.baseTable, targetTable(entityType)
        )
        return command.block()
    }

    private fun <E : Any> targetTable(entityType: KClass<E>): KNonNullTableEx<E> {
        val type = ImmutableType.get(entityType)
        val root = NativeTableCore(null, type, nativeTableName(type), false)
        return NativeNonNullTable(root)
    }
}

private class NativeKLoadersImpl(private val client: NativeKSqlClientImpl) : KLoaders {

    private fun sourceId(source: Any, sourceType: ImmutableType): Any? {
        val spi = source as? org.babyfish.jimmer.runtime.ImmutableSpi ?: return null
        val idProp = sourceType.idProp
        if (!spi.__isLoaded(idProp.id)) return null
        return spi.__get(idProp.id)
    }

    private fun <E : Any> loadByIds(
        sourceType: ImmutableType,
        ids: Collection<Any>,
        fetcher: Fetcher<E>,
        con: SqlConnection? = null
    ): Map<Any, E> {
        if (ids.isEmpty()) return emptyMap()
        @Suppress("UNCHECKED_CAST")
        val kClass = sourceType.kotlinClass as KClass<E>
        return client.createQuery(kClass) {
            val core = (table as NativeNonNullTable<E>).core
            val idProp = core.immutableType.idProp
            val node = NativeColumnNode<Any>(core, idProp, nativeColumnName(idProp))
            where(NativeNonNullKExpression<Boolean>(
                org.babyfish.jimmer.sql.ast.expr.InPredicate(
                    node,
                    ids.map { org.babyfish.jimmer.sql.ast.expr.ConstantExpression(it) }
                )
            ))
            select(table.fetch(fetcher))
        }.execute(con).associateBy {
            (it as org.babyfish.jimmer.runtime.ImmutableSpi).__get(sourceType.idProp.id) as Any
        }
    }

    override fun <S : Any, T : Any> batchLoad(prop: KProperty1<S, T?>, sources: Collection<S>): Map<S, T> =
        batchLoadWith(prop, sources, null)

    @Suppress("UNCHECKED_CAST")
    internal fun <S : Any, T : Any> batchLoadWith(
        prop: KProperty1<S, T?>,
        sources: Collection<S>,
        con: SqlConnection?
    ): Map<S, T> {
        if (sources.isEmpty()) return emptyMap()
        val immutableProp = org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
        val sourceType = immutableProp.declaringType
        val sourceIds = sources.mapNotNull { sourceId(it, sourceType) }.distinct()
        if (sourceIds.isEmpty()) return emptyMap()
        val fetcher = org.babyfish.jimmer.sql.fetcher.Fetchers.of<Any>(sourceType).add(immutableProp.name)
        val loaded = loadByIds(sourceType, sourceIds, fetcher as Fetcher<Any>, con)
        val result = linkedMapOf<S, T>()
        for (source in sources) {
            val id = sourceId(source, sourceType) ?: continue
            val loadedSource = loaded[id] ?: continue
            val spi = loadedSource as org.babyfish.jimmer.runtime.ImmutableSpi
            if (!spi.__isLoaded(immutableProp.id)) continue
            val target = spi.__get(immutableProp.id) as? T ?: continue
            result[source] = target
        }
        return result
    }

    override fun <S : Any, T : Any> value(prop: KProperty1<S, T>): KValueLoader<S, T> =
        object : KValueLoader<S, T> {
            private val immutableProp = org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
            private var connection: SqlConnection? = null

            override fun forConnection(con: SqlConnection): KValueLoader<S, T> {
                val parent = this
                return object : KValueLoader<S, T> {
                    override fun forConnection(con2: SqlConnection): KValueLoader<S, T> = parent.forConnection(con2)
                    override fun load(source: S): T = parent.batchLoadWith(con, listOf(source))[source]!!
                    override fun batchLoad(sources: Collection<S>): Map<S, T> = parent.batchLoadWith(con, sources)
                }
            }

            override fun load(source: S): T = batchLoad(listOf(source))[source]!!

            internal fun batchLoadWith(con: SqlConnection?, sources: Collection<S>): Map<S, T> {
                val sourceType = immutableProp.declaringType
                val sourceIds = sources.mapNotNull { sourceId(it, sourceType) }.distinct()
                val result = linkedMapOf<S, T>()
                if (sourceIds.isEmpty()) {
                    for (source in sources) {
                        val spi = source as? org.babyfish.jimmer.runtime.ImmutableSpi ?: continue
                        if (spi.__isLoaded(immutableProp.id)) {
                            @Suppress("UNCHECKED_CAST")
                            result[source] = spi.__get(immutableProp.id) as T
                        }
                    }
                    return result
                }
                val fetcher = org.babyfish.jimmer.sql.fetcher.Fetchers.of<Any>(sourceType).add(immutableProp.name)
                @Suppress("UNCHECKED_CAST")
                val loaded = loadByIds(sourceType, sourceIds, fetcher as Fetcher<Any>, con)
                for (source in sources) {
                    val id = sourceId(source, sourceType) ?: continue
                    val loadedSource = loaded[id] ?: continue
                    val spi = loadedSource as org.babyfish.jimmer.runtime.ImmutableSpi
                    if (!spi.__isLoaded(immutableProp.id)) continue
                    @Suppress("UNCHECKED_CAST")
                    result[source] = spi.__get(immutableProp.id) as T
                }
                return result
            }

            override fun batchLoad(sources: Collection<S>): Map<S, T> = batchLoadWith(null, sources)
        }

    override fun <S : Any, T : Any> reference(prop: KProperty1<S, T?>): KReferenceLoader<S, T> =
        object : KReferenceLoader<S, T> {
            override fun forConnection(con: SqlConnection): KReferenceLoader<S, T> =
                ReferenceLoaderWithConnection(prop, con)

            override fun forFilter(filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit): KReferenceLoader<S, T> = this
            override fun load(source: S, con: SqlConnection?): T? = batchLoad(listOf(source), con)[source]
            override fun batchLoad(sources: Collection<S>, con: SqlConnection?): Map<S, T> =
                batchLoadWith(prop, sources, con)
        }

    private inner class ReferenceLoaderWithConnection<S : Any, T : Any>(
        private val prop: KProperty1<S, T?>,
        private val connection: SqlConnection
    ) : KReferenceLoader<S, T> {
        override fun forConnection(con: SqlConnection): KReferenceLoader<S, T> =
            ReferenceLoaderWithConnection(prop, con)
        override fun forFilter(filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit): KReferenceLoader<S, T> = this
        override fun load(source: S, con: SqlConnection?): T? =
            batchLoad(listOf(source), con)[source]
        override fun batchLoad(sources: Collection<S>, con: SqlConnection?): Map<S, T> =
            batchLoadWith(prop, sources, con ?: connection)
    }

    override fun <S : Any, T : Any> list(prop: KProperty1<S, List<T>>): KListLoader<S, T> =
        object : KListLoader<S, T> {
            override fun forConnection(con: SqlConnection): KListLoader<S, T> =
                ListLoaderWithConnection(prop, con)
            override fun forFilter(filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit): KListLoader<S, T> =
                FilteredListLoader(prop, null, filter)
            override fun load(source: S, con: SqlConnection?): List<T> =
                batchLoad(listOf(source), con)[source] ?: emptyList()
            override fun batchLoad(sources: Collection<S>, con: SqlConnection?): Map<S, List<T>> =
                batchLoadList(prop, sources, con, null)
        }

    private inner class FilteredListLoader<S : Any, T : Any>(
        private val prop: KProperty1<S, List<T>>,
        private val connection: SqlConnection?,
        private val filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit
    ) : KListLoader<S, T> {
        override fun forConnection(con: SqlConnection): KListLoader<S, T> =
            FilteredListLoader(prop, con, filter)
        override fun forFilter(filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit): KListLoader<S, T> =
            FilteredListLoader(prop, connection, filter)
        override fun load(source: S, con: SqlConnection?): List<T> =
            batchLoad(listOf(source), con)[source] ?: emptyList()
        override fun batchLoad(sources: Collection<S>, con: SqlConnection?): Map<S, List<T>> =
            batchLoadList(prop, sources, con ?: connection, filter)
    }

    private inner class ListLoaderWithConnection<S : Any, T : Any>(
        private val prop: KProperty1<S, List<T>>,
        private val connection: SqlConnection
    ) : KListLoader<S, T> {
        override fun forConnection(con: SqlConnection): KListLoader<S, T> =
            ListLoaderWithConnection(prop, con)
        override fun forFilter(filter: org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit): KListLoader<S, T> =
            FilteredListLoader(prop, connection, filter)
        override fun load(source: S, con: SqlConnection?): List<T> =
            batchLoad(listOf(source), con)[source] ?: emptyList()
        override fun batchLoad(sources: Collection<S>, con: SqlConnection?): Map<S, List<T>> =
            batchLoadList(prop, sources, con ?: connection, null)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <S : Any, T : Any> batchLoadList(
        prop: KProperty1<S, List<T>>,
        sources: Collection<S>,
        con: SqlConnection?,
        filter: (org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl<T>.() -> Unit)?
    ): Map<S, List<T>> {
        val immutableProp = org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
        val sourceType = immutableProp.declaringType
        val targetType = immutableProp.targetType
        val result = linkedMapOf<S, List<T>>()
        val backProp = NativeFetcherListLoader.findBackProp(immutableProp, targetType, sourceType)
        val hasMiddle = immutableProp.middleTableName != null || immutableProp.mappedBy?.middleTableName != null
        if (backProp == null && !hasMiddle) {
            for (source in sources) result[source] = emptyList()
            return result
        }
        val ids = sources.mapNotNull { sourceId(it, sourceType) }.distinct()
        val grouped = if (ids.isEmpty()) emptyMap() else {
            val nativeFilter = filter?.let {
                org.babyfish.jimmer.sql.kt.fetcher.impl.NativeFieldFilterImpl(it)
            }
            NativeFetcherListLoader.queryChildren(
                client.runtime, con, targetType, backProp, sourceType, null, ids, immutableProp, nativeFilter,
                includeAllScalar = true
            )
        }
        for (source in sources) {
            val id = sourceId(source, sourceType)
            result[source] = ((if (id != null) grouped[id] ?: emptyList() else emptyList()) as List<T>)
        }
        return result
    }
}

private class NativeAssociationsImpl(
    private val client: NativeKSqlClientImpl,
    private val prop: KProperty1<*, *>,
    private val connection: SqlConnection? = null,
    private val reversed: Boolean = false,
    private val ignoreConflictFlag: Boolean? = null,
    private val deleteUnnecessaryFlag: Boolean? = null
) : KAssociations {
    private val runtime get() = client.runtime
    private val meta = NativeAssociationMetadata.of(
        org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
    )
    private val sourceColumn: String =
        if (reversed) meta.targetColumn else meta.sourceColumn
    private val targetColumn: String =
        if (reversed) meta.sourceColumn else meta.targetColumn
    private val sourceType =
        if (reversed) meta.targetType else meta.sourceType
    private val targetType =
        if (reversed) meta.sourceType else meta.targetType
    private val sourceDbType = nativeDbType(sourceType.idProp)
    private val targetDbType = nativeDbType(targetType.idProp)

    override fun forConnection(con: SqlConnection): KAssociations =
        NativeAssociationsImpl(client, prop, con, reversed, ignoreConflictFlag, deleteUnnecessaryFlag)

    override fun reverse(): KAssociations =
        NativeAssociationsImpl(client, prop, connection, !reversed, ignoreConflictFlag, deleteUnnecessaryFlag)

    override fun ignoreConflict(ignoreConflict: Boolean): KAssociations =
        NativeAssociationsImpl(client, prop, connection, reversed, ignoreConflict, deleteUnnecessaryFlag)

    override fun deleteUnnecessary(deleteUnnecessary: Boolean): KAssociations =
        NativeAssociationsImpl(client, prop, connection, reversed, ignoreConflictFlag, deleteUnnecessary)

    override fun dumbBatchAcceptable(acceptable: Boolean): KAssociations = this

    override fun save(
        sourceId: Any,
        targetId: Any,
        ignoreConflict: Boolean?,
        deleteUnnecessary: Boolean?,
        con: SqlConnection?
    ): Int = savePairs(
        con ?: connection,
        listOf(sourceId to targetId),
        ignoreConflict ?: ignoreConflictFlag ?: false,
        deleteUnnecessary ?: deleteUnnecessaryFlag ?: false
    )

    override fun saveAll(
        sourceIds: Collection<*>,
        targetIds: Collection<*>,
        ignoreConflict: Boolean?,
        deleteUnnecessary: Boolean?,
        con: SqlConnection?
    ): Int {
        val pairs = ArrayList<Pair<Any, Any>>()
        for (sourceId in sourceIds) {
            if (sourceId == null) continue
            for (targetId in targetIds) {
                if (targetId == null) continue
                pairs.add(sourceId to targetId)
            }
        }
        return savePairs(
            con ?: connection,
            pairs,
            ignoreConflict ?: ignoreConflictFlag ?: false,
            deleteUnnecessary ?: deleteUnnecessaryFlag ?: false
        )
    }

    override fun saveAll(
        idTuples: Collection<Tuple2<*, *>>,
        ignoreConflict: Boolean?,
        deleteUnnecessary: Boolean?,
        con: SqlConnection?
    ): Int {
        val pairs = idTuples.mapNotNull { tuple ->
            val source = tuple._1 ?: return@mapNotNull null
            val target = tuple._2 ?: return@mapNotNull null
            source to target
        }
        return savePairs(
            con ?: connection,
            pairs,
            ignoreConflict ?: ignoreConflictFlag ?: false,
            deleteUnnecessary ?: deleteUnnecessaryFlag ?: false
        )
    }

    private fun savePairs(
        con: SqlConnection?,
        pairs: List<Pair<Any, Any>>,
        ignoreConflict: Boolean,
        deleteUnnecessary: Boolean
    ): Int {
        if (pairs.isEmpty()) return 0
        if (deleteUnnecessary) {
            val bySource = pairs.groupBy({ it.first }, { it.second })
            var deleted = 0
            for ((sourceId, retainedTargets) in bySource) {
                val sql = buildString {
                    append("delete from ").append(meta.middleTable)
                        .append(" where ").append(sourceColumn).append(" = ?")
                    if (retainedTargets.isNotEmpty()) {
                        append(" and ").append(targetColumn).append(" not in (")
                        retainedTargets.forEachIndexed { index, _ ->
                            if (index != 0) append(", ")
                            append("?")
                        }
                        append(")")
                    }
                }
                val parameters = ArrayList<org.babyfish.jimmer.sql.db.SqlParameter>()
                parameters.add(
                    org.babyfish.jimmer.sql.db.SqlParameter(1, sourceId, sourceDbType)
                )
                for (targetId in retainedTargets) {
                    parameters.add(
                        org.babyfish.jimmer.sql.db.SqlParameter(
                            parameters.size + 1,
                            targetId,
                            targetDbType
                        )
                    )
                }
                deleted += runtime.update(
                    con,
                    org.babyfish.jimmer.sql.db.SqlCommand(sql, parameters)
                )
            }
            if (deleteUnnecessary) {
                val inserted = insertMissingPairs(con, pairs, ignoreConflict)
                return deleted + inserted
            }
        }
        return insertMissingPairs(con, pairs, ignoreConflict)
    }

    private fun insertMissingPairs(
        con: SqlConnection?,
        pairs: List<Pair<Any, Any>>,
        ignoreConflict: Boolean
    ): Int {
        var pending = pairs
        if (ignoreConflict) {
            val existing = fetchExistingPairs(con, pairs)
            if (existing.isNotEmpty()) {
                pending = pairs.filter { it !in existing }
            }
        }
        if (pending.isEmpty()) return 0
        val sql = buildString {
            append("insert into ").append(meta.middleTable)
                .append("(").append(sourceColumn).append(", ").append(targetColumn)
                .append(") values(?, ?)")
        }
        val rows = pending.map { (sourceId, targetId) ->
            listOf(
                org.babyfish.jimmer.sql.db.SqlParameter(1, sourceId, sourceDbType),
                org.babyfish.jimmer.sql.db.SqlParameter(2, targetId, targetDbType)
            )
        }
        return runtime.updateBatch(
            con,
            org.babyfish.jimmer.sql.db.SqlCommand(sql, emptyList(), rows)
        ).sum()
    }

    private fun fetchExistingPairs(
        con: SqlConnection?,
        pairs: List<Pair<Any, Any>>
    ): Set<Pair<Any?, Any?>> {
        if (pairs.isEmpty()) return emptySet()
        val sql = buildString {
            append("select ").append(sourceColumn).append(", ").append(targetColumn)
                .append(" from ").append(meta.middleTable)
                .append(" where (").append(sourceColumn).append(", ").append(targetColumn)
                .append(") in (")
            pairs.forEachIndexed { index, _ ->
                if (index != 0) append(", ")
                append("(?, ?)")
            }
            append(")")
        }
        val parameters = ArrayList<org.babyfish.jimmer.sql.db.SqlParameter>()
        for ((sourceId, targetId) in pairs) {
            parameters.add(
                org.babyfish.jimmer.sql.db.SqlParameter(
                    parameters.size + 1,
                    sourceId,
                    sourceDbType
                )
            )
            parameters.add(
                org.babyfish.jimmer.sql.db.SqlParameter(
                    parameters.size + 1,
                    targetId,
                    targetDbType
                )
            )
        }
        val rows = runtime.queryRows(
            con,
            org.babyfish.jimmer.sql.db.SqlCommand(sql, parameters),
            emptyList()
        )
        return rows.mapNotNull { row ->
            if (row.size < 2) null else row[0] to row[1]
        }.toSet()
    }

    override fun delete(sourceId: Any, targetId: Any, con: SqlConnection?): Int {
        val sql = "delete from ${meta.middleTable} where $sourceColumn = ? and $targetColumn = ?"
        return runtime.update(
            con ?: connection,
            org.babyfish.jimmer.sql.db.SqlCommand(
                sql,
                listOf(
                    org.babyfish.jimmer.sql.db.SqlParameter(1, sourceId, sourceDbType),
                    org.babyfish.jimmer.sql.db.SqlParameter(2, targetId, targetDbType)
                )
            )
        )
    }

    override fun deleteAll(sourceIds: Collection<*>, targetIds: Collection<*>, con: SqlConnection?): Int {
        val pairs = sourceIds.flatMap { sourceId ->
            targetIds.mapNotNull { targetId ->
                if (sourceId == null || targetId == null) null else sourceId to targetId
            }
        }
        return deleteAllPairs(con, pairs)
    }

    override fun deleteAll(idTuples: Collection<Tuple2<*, *>>, con: SqlConnection?): Int {
        val pairs = idTuples.mapNotNull { tuple ->
            val source = tuple._1 ?: return@mapNotNull null
            val target = tuple._2 ?: return@mapNotNull null
            source to target
        }
        return deleteAllPairs(con, pairs)
    }

    private fun deleteAllPairs(con: SqlConnection?, pairs: List<Pair<Any, Any>>): Int {
        if (pairs.isEmpty()) return 0
        val sql = buildString {
            append("delete from ").append(meta.middleTable)
                .append(" where (").append(sourceColumn).append(", ").append(targetColumn)
                .append(") in (")
            pairs.forEachIndexed { index, _ ->
                if (index != 0) append(", ")
                append("(?, ?)")
            }
            append(")")
        }
        val parameters = ArrayList<org.babyfish.jimmer.sql.db.SqlParameter>()
        for ((sourceId, targetId) in pairs) {
            parameters.add(
                org.babyfish.jimmer.sql.db.SqlParameter(
                    parameters.size + 1,
                    sourceId,
                    sourceDbType
                )
            )
            parameters.add(
                org.babyfish.jimmer.sql.db.SqlParameter(
                    parameters.size + 1,
                    targetId,
                    targetDbType
                )
            )
        }
        return runtime.update(
            con ?: connection,
            org.babyfish.jimmer.sql.db.SqlCommand(sql, parameters)
        )
    }
}
