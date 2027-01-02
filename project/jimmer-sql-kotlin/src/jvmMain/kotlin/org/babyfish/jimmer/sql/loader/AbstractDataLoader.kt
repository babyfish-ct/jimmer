package org.babyfish.jimmer.sql.loader

import org.babyfish.jimmer.impl.util.CollectionUtils
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.TypedTransientResolver
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.EntitiesImpl
import org.babyfish.jimmer.sql.ast.impl.query.AbstractMutableQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MergedTypedRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.Queries
import org.babyfish.jimmer.sql.ast.impl.table.FetcherSelectionImpl
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.sql.ast.query.MutableQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.query.Sortable
import org.babyfish.jimmer.sql.ast.query.TypedRootQuery
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheAbandonedCallback
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.impl.FetchPath
import org.babyfish.jimmer.sql.fetcher.impl.FetcherFactory
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.fetcher.impl.FetcherUtil
import org.babyfish.jimmer.sql.fetcher.impl.FieldFilterArgsImpl
import org.babyfish.jimmer.sql.filter.CacheableFilter
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.Storage
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.SortedMap
import java.util.TreeMap

@Suppress("UNCHECKED_CAST")
abstract class AbstractDataLoader {

    private val sqlClient: JSqlClientImplementor

    private val con: Connection?

    private val path: FetchPath

    private val prop: ImmutableProp

    private val storage: Storage

    private val remote: Boolean

    private val sourceIdProp: ImmutableProp

    private val targetIdProp: ImmutableProp?

    private val globalFiler: Filter<Props>?

    private val propFilter: FieldFilter<Table<ImmutableSpi>>?

    private val limit: Int

    private val offset: Long

    private val rawValue: Boolean

    private val resolver: TransientResolver<*, *>?

    private val fetcher: FetcherImplementor<ImmutableSpi>?

    protected constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        entityType: ImmutableType?,
        path: FetchPath?,
        prop: ImmutableProp,
        fetcher: Fetcher<*>?,
        parentRecursionStrategy: RecursionStrategy<*>?,
        propFilter: FieldFilter<*>?,
        limit: Int,
        offset: Int,
        rawValue: Boolean
    ) {
        if (prop.dependencies.isNotEmpty()) {
            throw IllegalArgumentException(
                "\"$prop\" is view(@IdView, @ManyToManyView, @Formula) based on other properties"
            )
        }
        if (!prop.isAssociation(TargetLevel.ENTITY) && !prop.hasTransientResolver()) {
            throw IllegalArgumentException(
                "\"$prop\" is neither association nor transient with resolver"
            )
        }
        if ((limit != Int.MAX_VALUE || offset != 0) && !prop.isReferenceList(TargetLevel.PERSISTENT)) {
            throw IllegalArgumentException(
                "Cannot specify association property \"" +
                    prop +
                    "\" because it not list association(one-to-many/many-to-many)"
            )
        }
        if (!prop.isAssociation(TargetLevel.ENTITY)) {
            if (fetcher != null) {
                throw IllegalArgumentException(
                    "Cannot specify fetcher for scalar prop \"" +
                        prop +
                        "\""
                )
            }
            if (propFilter != null) {
                throw IllegalArgumentException(
                    "Cannot specify filter for scalar prop \"" +
                        prop +
                        "\""
                )
            }
            if (limit != Int.MAX_VALUE) {
                throw IllegalArgumentException(
                    "Cannot specify limit for scalar prop \"" +
                        prop +
                        "\""
                )
            }
            if (offset != 0) {
                throw IllegalArgumentException(
                    "Cannot specify limit for scalar prop \"" +
                        prop +
                        "\""
                )
            }
        }
        if (entityType != null) {
            if (!entityType.isEntity) {
                throw IllegalArgumentException(
                    "\"$entityType\" is not entity"
                )
            }
        } else if (!prop.declaringType.isEntity) {
            throw IllegalArgumentException(
                "\"$prop\" is not declared in entity"
            )
        }
        this.sqlClient = sqlClient
        this.con = con
        this.path = FetchPath.of(path, prop)
        this.prop = prop
        this.storage = prop.getStorage<Storage>(sqlClient.metadataStrategy)
        this.remote = prop.isRemote
        this.sourceIdProp = prop.declaringType.idProp
        val propTargetType = nullableTargetType(prop)
        this.targetIdProp = if (propTargetType != null) propTargetType.idProp else null
        this.globalFiler = if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            sqlClient.filters.getTargetFilter(prop)
        } else {
            null
        }
        this.propFilter = propFilter as FieldFilter<Table<ImmutableSpi>>?
        if (propFilter != null && prop.isReference(TargetLevel.ENTITY) && !prop.isNullable) {
            throw ExecutionException(
                "Cannot apply field filter of object fetcher for \"" +
                    prop +
                    "\" because that property is not nullable"
            )
        }
        this.limit = limit
        this.offset = offset.toLong()
        this.rawValue = rawValue
        if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            this.resolver = null
            this.fetcher = if (fetcher != null) {
                fetcher as FetcherImplementor<ImmutableSpi>
            } else {
                FetcherImpl(prop.targetType.javaClass as Class<ImmutableSpi>)
            }
        } else {
            this.resolver = sqlClient.getResolver(prop)
            if (prop.isAssociation(TargetLevel.ENTITY)) {
                this.fetcher = if (fetcher != null) {
                    fetcher as FetcherImplementor<ImmutableSpi>
                } else {
                    FetcherImpl(prop.targetType.javaClass as Class<ImmutableSpi>)
                }
            } else {
                this.fetcher = null
            }
        }
    }

    open fun load(sources: Collection<@JvmSuppressWildcards ImmutableSpi>): Map<ImmutableSpi, Any?> {
        if (sources.isEmpty()) {
            return emptyMap()
        }
        if (resolver != null) {
            return loadTransients(sources)
        }
        if (storage is ColumnDefinition) {
            return loadParents(sources)
        }
        if (prop.isReferenceList(TargetLevel.ENTITY)) {
            return loadTargetMultiMap(sources)
        }
        return loadTargetMap(sources)
    }

    private fun loadTransients(sources: Collection<ImmutableSpi>): Map<ImmutableSpi, Any?> {
        val sourceIds = toSourceIds(sources)
        val resolver = this.resolver as TransientResolver<Any, Any?>
        val cache = sqlClient.caches.getPropertyCache<Any, Any?>(prop)
        val parameterMapRef = resolver.getParameterMapRef()
        val parameterMap = parameterMapRef?.value?.let { standardParameterMap(it) }
        val parameterizedCache: Cache.Parameterized<Any, Any?>? =
            if (cache is Cache.Parameterized<*, *>) {
                cache as Cache.Parameterized<Any, Any?>
            } else {
                null
            }
        val useCache: Boolean
        if (cache != null) {
            if (parameterMapRef == null) {
                useCache = false
                val callback = sqlClient.caches.abandonedCallback
                if (callback != null) {
                    callback.abandoned(prop, CacheAbandonedCallback.Reason.CACHEABLE_FILTER_REQUIRED)
                }
            } else {
                if (parameterMap != null && parameterMap.isNotEmpty() && parameterizedCache == null) {
                    useCache = false
                    val callback = sqlClient.caches.abandonedCallback
                    if (callback != null) {
                        callback.abandoned(prop, CacheAbandonedCallback.Reason.PARAMETERIZED_CACHE_REQUIRED)
                    }
                } else {
                    useCache = true
                }
            }
        } else {
            useCache = false
        }

        if (!useCache) {
            val ctx = TransientResolverContext.push(con!!, prop, resolver, sourceIds)
            val fetchedMap: Map<Any, Any?> = try {
                fetchResolvedMap(resolveWithDefaultValue(resolver, sourceIds, sources, ctx))
            } finally {
                TransientResolverContext.pop(ctx)
            }
            return Utils.joinCollectionAndMap(
                sources,
                { toSourceId(it) },
                fetchedMap
            )
        }

        val env = CacheEnvironment<Any, Any?>(
            sqlClient,
            con,
            { ids ->
                val ctx = TransientResolverContext.push(con!!, prop, resolver, ids)
                try {
                    resolveWithDefaultValue(resolver, ids, null, ctx)
                } finally {
                    TransientResolverContext.pop(ctx)
                }
            },
            false
        )
        val cachedMap = if (parameterMap != null && parameterMap.isNotEmpty() && parameterizedCache != null) {
            parameterizedCache.getAll(sourceIds, parameterMap, env)
        } else {
            cache!!.getAll(sourceIds, env)
        }
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            fetchResolvedMap(cachedMap)
        )
    }

    private fun loadParents(sources: Collection<ImmutableSpi>): Map<ImmutableSpi, ImmutableSpi?> {
        val fkCache = sqlClient.caches.getPropertyCache<Any, Any?>(prop)
        val parameters = getParameters()
        if (!remote && !useCache(fkCache, parameters)) {
            return loadParentsDirectly(sources)
        }
        val fkMap = LinkedHashMap<Any, Any?>((sources.size * 4 + 2) / 3)
        val missedFkSourceIds = ArrayList<Any>()
        for (source in sources) {
            if (source.__isLoaded(prop.id)) {
                val target = source.__get(prop.id) as ImmutableSpi?
                if (target != null) {
                    fkMap[toSourceId(source)] = toTargetId(target)
                }
            } else {
                missedFkSourceIds.add(toSourceId(source))
            }
        }
        if (missedFkSourceIds.isNotEmpty()) {
            val missedFkMap: Map<Any, Any?> = if (remote) {
                queryForeignKeyMap(missedFkSourceIds)
            } else {
                val env = CacheEnvironment<Any, Any?>(
                    sqlClient,
                    con,
                    { keys -> queryForeignKeyMap(keys) },
                    false
                )
                if (parameters != null) {
                    (fkCache!! as Cache.Parameterized<Any, Any?>).getAll(
                        missedFkSourceIds,
                        parameters,
                        env
                    )
                } else {
                    fkCache!!.getAll(missedFkSourceIds, env)
                }
            }
            for (sourceId in missedFkSourceIds) {
                val fk = missedFkMap[sourceId]
                if (fk != null) {
                    fkMap[sourceId] = fk
                }
            }
        }
        val targetMap = Utils.joinMaps(
            fkMap,
            Utils.toMap(
                { toTargetId(it) },
                findTargets(LinkedHashSet(fkMap.values))
            )
        )
        return Utils.joinCollectionAndMap(sources, { toSourceId(it) }, targetMap)
    }

    private fun loadParentsDirectly(
        sources: Collection<ImmutableSpi>
    ): Map<ImmutableSpi, ImmutableSpi?> {
        val fkMap = LinkedHashMap<Any, Any?>((sources.size * 4 + 2) / 3)
        val missedFkSourceIds = ArrayList<Any>()
        for (source in sources) {
            if (source.__isLoaded(prop.id)) {
                val target = source.__get(prop.id) as ImmutableSpi?
                if (target != null) {
                    fkMap[toSourceId(source)] = toTargetId(target)
                }
            } else {
                missedFkSourceIds.add(toSourceId(source))
            }
        }
        var map1: Map<Any, ImmutableSpi?>? = null
        if (fkMap.isNotEmpty()) {
            map1 = if (isUnreliableParentId()) {
                Utils.joinMaps(
                    fkMap,
                    Utils.toMap(
                        { toTargetId(it) },
                        queryTargets(fkMap.values)
                    )
                )
            } else {
                Utils.joinMaps(
                    fkMap,
                    Utils.toMap(
                        { toTargetId(it) },
                        findTargets(LinkedHashSet(fkMap.values))
                    )
                )
            }
        }
        var map2: Map<Any, ImmutableSpi?>? = null
        if (missedFkSourceIds.isNotEmpty()) {
            if (isUnreliableParentId() || !isIdOnlyFetcher()) {
                map2 = Tuple2.toMap(
                    querySourceTargetPairs(missedFkSourceIds)
                )
            } else {
                val loadedFkMap = queryForeignKeyMap(missedFkSourceIds)
                val map = LinkedHashMap<Any, ImmutableSpi?>((missedFkSourceIds.size * 4 + 2) / 3)
                for (sourceId in missedFkSourceIds) {
                    val targetId = loadedFkMap[sourceId]
                    map[sourceId] = makeIdOnlyTarget(targetId)
                }
                map2 = map
            }
        }
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            Utils.mergeMap(map1, map2)
        )
    }

    private fun loadTargetMap(sources: Collection<ImmutableSpi>): Map<ImmutableSpi, ImmutableSpi?> {
        val cache = sqlClient.caches.getPropertyCache<Any, Any?>(prop)
        val parameters = getParameters()
        if (!remote && !useCache(cache, parameters)) {
            return loadTargetMapDirectly(sources)
        }
        val mappedBy = prop.mappedBy
        if (remote && mappedBy != null) {
            val tuples: List<Tuple2<Any?, ImmutableSpi>>
            try {
                tuples = sqlClient
                    .microServiceExchange!!
                    .findByAssociatedIds(
                        prop.targetType.microServiceName,
                        mappedBy,
                        toSourceIds(sources),
                        FetcherFactory.excludeMicroServiceNameExceptRoot(
                            fetcher!!,
                            prop.declaringType.microServiceName
                        )
                    )
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot load the remote association \"" +
                        prop +
                        "\" because error raised",
                    ex
                )
            }
            return Utils.joinCollectionAndMap(
                sources,
                { toSourceId(it) },
                Tuple2.toMap(tuples)
            )
        }
        val sourceIds = toSourceIds(sources)
        val idMap: Map<Any, Any?> = if (remote) {
            Tuple2.toMap(querySourceTargetIdPairs(sourceIds))
        } else {
            val env = CacheEnvironment<Any, Any?>(
                sqlClient,
                con,
                { ids ->
                    val map: Map<Any, Any?> = Tuple2.toMap(querySourceTargetIdPairs(ids))
                    map
                },
                false
            )
            if (parameters != null) {
                (cache!! as Cache.Parameterized<Any, Any?>).getAll(sourceIds, parameters, env)
            } else {
                cache!!.getAll(sourceIds, env)
            }
        }
        val targetMap = Utils.toMap(
            { toTargetId(it) },
            findTargets(LinkedHashSet(idMap.values))
        )
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            Utils.joinMaps(idMap, targetMap)
        )
    }

    private fun loadTargetMapDirectly(sources: Collection<ImmutableSpi>): Map<ImmutableSpi, ImmutableSpi?> {
        val sourceIds = toSourceIds(sources)
        val targetMap: Map<Any, ImmutableSpi?> =
            if (globalFiler != null || propFilter != null || !isIdOnlyFetcher()) {
                Tuple2.toMap(
                    querySourceTargetPairs(sourceIds)
                )
            } else {
                Tuple2.toMap(
                    querySourceTargetIdPairs(sourceIds)
                ) { makeIdOnlyTarget(it) }
            }
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            targetMap
        )
    }

    private fun loadTargetMultiMap(
        sources: Collection<ImmutableSpi>
    ): Map<ImmutableSpi, List<ImmutableSpi?>> {
        val cache = sqlClient.caches.getPropertyCache<Any, List<Any>?>(prop)
        val parameters = getParameters()
        if (!remote && !useCache(cache, parameters)) {
            return loadTargetMultiMapDirectly(sources)
        }
        val mappedBy = prop.mappedBy
        if (remote && mappedBy != null) {
            val tuples: List<Tuple2<Any?, ImmutableSpi>>
            try {
                tuples = sqlClient
                    .microServiceExchange!!
                    .findByAssociatedIds(
                        prop.targetType.microServiceName,
                        mappedBy,
                        toSourceIds(sources),
                        FetcherFactory.excludeMicroServiceNameExceptRoot(
                            fetcher!!,
                            prop.declaringType.microServiceName
                        )
                    )
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot load the remote association \"" +
                        prop +
                        "\" because error raised",
                    ex
                )
            }
            return Utils.joinCollectionAndMap(
                sources,
                { toSourceId(it) },
                Tuple2.toMultiMap(tuples)
            )
        }
        val sourceIds = toSourceIds(sources)
        val idMultiMap: Map<Any, List<Any>?> = if (remote) {
            Tuple2.toMultiMap(
                querySourceTargetIdPairs(sourceIds)
            )
        } else {
            val env = CacheEnvironment<Any, List<Any>?>(
                sqlClient,
                con,
                { ids ->
                    val map: Map<Any, List<Any>?> =
                        Tuple2.toMultiMap(querySourceTargetIdPairs(ids))
                    map
                },
                false
            )
            if (parameters != null) {
                (cache!! as Cache.Parameterized<Any, List<Any>?>).getAll(sourceIds, parameters, env)
            } else {
                cache!!.getAll(sourceIds, env)
            }
        }
        val targetMap = Utils.toMap(
            { toTargetId(it) },
            findTargets(
                idMultiMap
                    .values
                    .filterNotNull()
                    .flatMap { it }
                    .distinct()
            )
        )
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            Utils.joinMultiMapAndMap(idMultiMap, targetMap, prop.comparator)
        )
    }

    private fun loadTargetMultiMapDirectly(
        sources: Collection<ImmutableSpi>
    ): Map<ImmutableSpi, List<ImmutableSpi?>> {
        val sourceIds = toSourceIds(sources)
        val targetMap: Map<Any, List<ImmutableSpi?>> =
            if (globalFiler != null || propFilter != null || !isIdOnlyFetcher()) {
                Tuple2.toMultiMap(
                    querySourceTargetPairs(sourceIds)
                )
            } else {
                Tuple2.toMultiMap(
                    querySourceTargetIdPairs(sourceIds)
                ) { makeIdOnlyTarget(it) }
            }
        return Utils.joinCollectionAndMap(
            sources,
            { toSourceId(it) },
            targetMap
        )
    }

    private fun queryForeignKeyMap(sourceIds: Collection<Any>): Map<Any, Any?> {
        if (sourceIds.size == 1) {
            val sourceId = CollectionUtils.first(sourceIds)
            val targetIds = Queries.createQuery<Any>(
                sqlClient,
                prop.declaringType,
                ExecutionPurpose.LOAD,
                FilterLevel.IGNORE_ALL
            ) { q, source ->
                val pkExpr = source.get<Any>(sourceIdProp)
                val targetTable = source.join<Table<*>>(prop)
                val fkExpr = source.getAssociatedId<Any>(prop)
                q.where(pkExpr.eq(sourceId))
                q.where(fkExpr.isNotNull())
                applyPropFilter(q, targetTable, sourceIds)
                applyGlobalFilter(q, targetTable)
                applyDefaultOrder(q, targetTable)
                q.select(fkExpr)
            }.execute(con)
            return Utils.toMap(sourceId, targetIds)
        }
        val tuples = Queries.createQuery<Tuple2<Any, Any>>(
            sqlClient,
            prop.declaringType,
            ExecutionPurpose.LOAD,
            FilterLevel.IGNORE_ALL
        ) { q, source ->
            val pkExpr = source.get<Any>(sourceIdProp)
            val targetTable = source.join<Table<*>>(prop)
            val fkExpr = source.getAssociatedId<Any>(prop)
            q.where(pkExpr.`in`(sourceIds))
            q.where(fkExpr.isNotNull())
            applyPropFilter(q, targetTable, sourceIds)
            applyGlobalFilter(q, targetTable)
            applyDefaultOrder(q, targetTable)
            q.select(pkExpr, fkExpr)
        }.execute(con)
        return Tuple2.toMap(tuples)
    }

    private fun querySourceTargetIdPairs(sourceIds: Collection<Any>): List<Tuple2<Any, Any>> {
        if (propFilter == null && prop.real.isMiddleTableDefinition) {
            if (sourceIds.size == 1) {
                val sourceId = CollectionUtils.first(sourceIds)
                val targetIds = Queries.createAssociationQuery<Any>(
                    sqlClient,
                    AssociationType.of(prop),
                    ExecutionPurpose.LOAD
                ) { q, association ->
                    val sourceIdExpr = association.sourceId<Any>()
                    val targetIdExpr = association.targetId<Any>()
                    val targetTable = association.target()!!
                    q.where(sourceIdExpr.eq(sourceId))
                    applyPropFilter(q, targetTable, sourceIds)
                    applyGlobalFilter(q, targetTable)
                    applyDefaultOrder(q, targetTable)
                    q.select(targetIdExpr)
                }.limit(limit, offset).execute(con)
                return Utils.toTuples(sourceId, targetIds)
            }
            if (limit != Int.MAX_VALUE || offset != 0L) {
                val queries = ArrayList<TypedRootQuery<Tuple2<Any, Any>>>(sourceIds.size)
                for (sourceId in sourceIds) {
                    queries.add(
                        Queries.createAssociationQuery<Tuple2<Any, Any>>(
                            sqlClient,
                            AssociationType.of(prop),
                            ExecutionPurpose.LOAD
                        ) { q, association ->
                            val sourceIdExpr = association.sourceId<Any>()
                            val targetIdExpr = association.targetId<Any>()
                            val targetTable = association.target()!!
                            q.where(sourceIdExpr.eq(sourceId))
                            applyPropFilter(q, targetTable, Collections.singletonList(sourceId))
                            applyGlobalFilter(q, targetTable)
                            applyDefaultOrder(q, targetTable)
                            q.select(sourceIdExpr, targetIdExpr)
                        }.limit(limit, offset)
                    )
                }
                return MergedTypedRootQueryImpl
                    .of<Tuple2<Any, Any>>("union all", *queries.toTypedArray())
                    .execute(con)
            }
            return Queries.createAssociationQuery<Tuple2<Any, Any>>(
                sqlClient,
                AssociationType.of(prop),
                ExecutionPurpose.LOAD
            ) { q, association ->
                val sourceIdExpr = association.sourceId<Any>()
                val targetIdExpr = association.targetId<Any>()
                val targetTable = association.target()!!
                q.where(sourceIdExpr.`in`(sourceIds))
                applyPropFilter(q, targetTable, sourceIds)
                applyGlobalFilter(q, targetTable)
                applyDefaultOrder(q, targetTable)
                q.select(sourceIdExpr, targetIdExpr)
            }.execute(con)
        }
        return executeTupleQuery(sourceIds) { target -> target.get<Any>(targetIdProp!!.name) }
    }

    private fun querySourceTargetPairs(
        sourceIds: Collection<Any>
    ): List<Tuple2<Any, ImmutableSpi>> =
        executeTupleQuery<ImmutableSpi>(sourceIds) { target ->
            FetcherSelectionImpl(target, path, fetcher!!)
        }

    private fun queryTargets(targetIds: Collection<Any?>): List<ImmutableSpi> =
        Queries.createQuery<ImmutableSpi>(
            sqlClient,
            prop.targetType,
            ExecutionPurpose.LOAD,
            FilterLevel.IGNORE_ALL
        ) { q, target ->
            val idExpr = target.get<Any?>(targetIdProp!!.name)
            q.where(idExpr.`in`(targetIds))
            applyPropFilter(q, target, targetIds)
            applyGlobalFilter(q, target)
            applyDefaultOrder(q, target)
            q.select(
                FetcherSelectionImpl(target as Table<ImmutableSpi>, path, fetcher!!)
            )
        }.execute(con)

    private fun <R> executeTupleQuery(
        sourceIds: Collection<Any>,
        valueExpressionGetter: (Table<ImmutableSpi>) -> Selection<*>
    ): List<Tuple2<Any, R>> {
        if (sourceIds.size == 1) {
            val sourceId = CollectionUtils.first(sourceIds)
            val results: List<R> = Queries.createQuery<R>(
                sqlClient,
                prop.targetType,
                ExecutionPurpose.LOAD,
                FilterLevel.IGNORE_ALL
            ) { q, target ->
                val sourceIdExpr = target.inverseGetAssociatedId<Any>(prop)
                q.where(sourceIdExpr.eq(sourceId))
                applyPropFilter(q, target, sourceIds)
                applyGlobalFilter(q, target)
                applyDefaultOrder(q, target)
                q.select(
                    valueExpressionGetter(target as Table<ImmutableSpi>) as Selection<R>
                )
            }.limit(limit, offset).execute(con)
            return Utils.toTuples(sourceId, results)
        }
        if (limit != Int.MAX_VALUE || offset != 0L) {
            val queries = ArrayList<TypedRootQuery<Tuple2<Any, R>>>(sourceIds.size)
            for (sourceId in sourceIds) {
                queries.add(
                    Queries.createQuery<Tuple2<Any, R>>(
                        sqlClient,
                        prop.targetType,
                        ExecutionPurpose.LOAD,
                        FilterLevel.IGNORE_ALL
                    ) { q, target ->
                        val sourceIdExpr = target.inverseGetAssociatedId<Any>(prop)
                        q.where(sourceIdExpr.eq(sourceId))
                        applyPropFilter(q, target, Collections.singletonList(sourceId))
                        applyGlobalFilter(q, target)
                        applyDefaultOrder(q, target)
                        q.select(
                            sourceIdExpr,
                            valueExpressionGetter(target as Table<ImmutableSpi>) as Selection<R>
                        )
                    }.limit(limit, offset)
                )
            }
            return MergedTypedRootQueryImpl
                .of<Tuple2<Any, R>>("union all", *queries.toTypedArray())
                .execute(con)
        }
        return Queries.createQuery<Tuple2<Any, R>>(
            sqlClient,
            prop.targetType,
            ExecutionPurpose.LOAD,
            FilterLevel.IGNORE_ALL
        ) { q, target ->
            val sourceIdExpr = target.inverseGetAssociatedId<Any>(prop)
            q.where(sourceIdExpr.`in`(sourceIds))
            applyPropFilter(q, target, sourceIds)
            applyGlobalFilter(q, target)
            applyDefaultOrder(q, target)
            q.select(
                sourceIdExpr,
                valueExpressionGetter(target as Table<ImmutableSpi>) as Selection<R>
            )
        }.execute(con)
    }

    private fun applyGlobalFilter(sortable: Sortable, table: Table<*>) {
        val query = sortable as AbstractMutableQueryImpl
        query.setOrderByPriority(AbstractMutableQueryImpl.ORDER_BY_PRIORITY_GLOBAL_FILTER)
        val tableImplementor: TableImplementor<*>? = when (table) {
            is TableImplementor<*> -> table
            is TableProxy<*> -> table.__unwrap()
            else -> null
        }
        if (tableImplementor == null) {
            throw AssertionError(
                "The table create by data loader must be table implementation or table wrapper"
            )
        }
        query.applyDataLoaderGlobalFilters(tableImplementor)
    }

    private fun applyPropFilter(
        query: MutableQuery,
        table: Table<*>,
        keys: Collection<Any?>
    ) {
        val filter = propFilter
        if (filter != null) {
            val queryImpl = query as AbstractMutableQueryImpl
            val args = FieldFilterArgsImpl.of<Table<ImmutableSpi>>(
                queryImpl,
                table as Table<ImmutableSpi>,
                keys
            )
            queryImpl.setOrderByPriority(AbstractMutableQueryImpl.ORDER_BY_PRIORITY_PROP_FILTER)
            filter.apply(args)
        }
    }

    private fun applyDefaultOrder(
        query: MutableQuery,
        table: Table<*>
    ) {
        val queryImpl = query as AbstractMutableQueryImpl
        if (queryImpl.acceptedOrderByPriority >
            AbstractMutableQueryImpl.ORDER_BY_PRIORITY_STATEMENT
        ) {
            return
        }
        val orderedItems = prop.orderedItems
        if (orderedItems.isNotEmpty() && !remote) {
            for (orderedItem in orderedItems) {
                val expr: Expression<*> = table.get<Any?>(orderedItem.prop.name)
                var orderMode = OrderMode.ASC
                if (orderedItem.isDesc) {
                    orderMode = OrderMode.DESC
                }
                query.orderBy(Order(expr, orderMode, orderedItem.nullsOrder))
            }
        }
    }

    private fun toSourceId(source: ImmutableSpi): Any =
        source.__get(sourceIdProp.id)!!

    private fun toSourceIds(sources: Collection<ImmutableSpi>): Set<Any> {
        val sourceIds = LinkedHashSet<Any>((sources.size * 4 + 2) / 3)
        for (source in sources) {
            sourceIds.add(toSourceId(source))
        }
        return sourceIds
    }

    private fun toTargetId(target: ImmutableSpi?): Any? {
        if (target == null) {
            return null
        }
        return target.__get(targetIdProp!!.id)
    }

    private fun findTargets(targetIds: Collection<Any?>): List<ImmutableSpi> {
        if (isIdOnlyFetcher() && !remote) {
            return makeIdOnlyTargets(targetIds)
        }
        if (remote) {
            try {
                return sqlClient.microServiceExchange!!.findByIds(
                    prop.targetType.microServiceName,
                    targetIds,
                    FetcherFactory.excludeMicroServiceNameExceptRoot(
                        fetcher!!,
                        prop.declaringType.microServiceName
                    )
                )
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot load the remote association \"" +
                        prop +
                        "\" because error raised",
                    ex
                )
            }
        }
        return (sqlClient.entities as EntitiesImpl)
            .forLoader()
            .forConnection(con!!)
            .findByIds(fetcher!!, targetIds)
    }

    private fun isIdOnlyFetcher(): Boolean {
        val fetcher = fetcher!!
        return fetcher.fieldMap.size < 2 && fetcher.__getTypeBranchFetcherMap().isEmpty()
    }

    private fun makeIdOnlyTargets(targetIds: Collection<Any?>): List<ImmutableSpi> =
        targetIds.map { makeIdOnlyTarget(it) } as List<ImmutableSpi>

    private fun makeIdOnlyTarget(id: Any?): ImmutableSpi? {
        if (id == null) {
            return null
        }
        return Internal.produce(prop.targetType, null) { draft ->
            (draft as DraftSpi).__set(targetIdProp!!.id, id)
        } as ImmutableSpi
    }

    private fun getParameters(): SortedMap<String, Any>? {
        val filter = globalFiler
        if (filter is CacheableFilter<*>) {
            val parameters = standardParameterMap(filter.parameters)!!
            if (parameters.isEmpty()) {
                return null
            }
            return parameters
        }
        if (filter != null) {
            return ILLEGAL_PARAMETERS
        }
        return null
    }

    private fun useCache(cache: Cache<*, *>?, parameters: Map<String, Any>?): Boolean {
        if (cache == null) {
            return false
        }
        if (remote) {
            return true
        }
        if (propFilter != null) {
            val callback = sqlClient.caches.abandonedCallback
            if (callback != null) {
                callback.abandoned(prop, CacheAbandonedCallback.Reason.FIELD_FILTER_USED)
            }
            return false
        }
        if (parameters === ILLEGAL_PARAMETERS) {
            val callback = sqlClient.caches.abandonedCallback
            if (callback != null) {
                callback.abandoned(prop, CacheAbandonedCallback.Reason.CACHEABLE_FILTER_REQUIRED)
            }
            return false
        }
        if (parameters != null && cache !is Cache.Parameterized<*, *>) {
            val callback = sqlClient.caches.abandonedCallback
            if (callback != null) {
                callback.abandoned(prop, CacheAbandonedCallback.Reason.PARAMETERIZED_CACHE_REQUIRED)
            }
            return false
        }
        return true
    }

    private class TypedTransientResolverContextImpl<E>(
        override val content: Collection<E>,
        override val prop: ImmutableProp
    ) : TypedTransientResolver.Context<E>

    /**
     * @param sources source immutable spi list, nullable
     */
    private fun resolveWithDefaultValue(
        resolver: TransientResolver<Any, Any?>,
        ids: Collection<Any>,
        sources: Collection<ImmutableSpi>?,
        ctx: TransientResolverContext
    ): Map<Any, Any?> {
        // The resolver may execute queries with fetchers and use their results immediately.
        // Those nested post-fetch tasks must be completed by their own fetcher context,
        // not appended to the outer context that is still resolving this transient property.
        val valueMap = FetcherUtil.withoutFetcherContext {
            if (resolver is TypedTransientResolver<*, *, *> && sources != null) {
                val context: TypedTransientResolver.Context<Any> =
                    TypedTransientResolverContextImpl<Any>(sources, prop)
                (resolver as TypedTransientResolver<Any, Any, Any?>).resolve(ids, context)
            } else {
                resolver.resolve(ids, ctx)
            }
        } as MutableMap<Any, Any?>

        if (valueMap.keys.containsAll(ids)) {
            return valueMap
        }
        var defaultValue: Any? = resolver.getDefaultValue()
        if (defaultValue == null && prop.isReferenceList(TargetLevel.OBJECT)) {
            defaultValue = emptyList<Any>()
        }
        for (id in ids) {
            if (!valueMap.containsKey(id)) {
                valueMap[id] = defaultValue
            }
        }
        return valueMap
    }

    private fun fetchResolvedMap(map: Map<Any, Any?>): Map<Any, Any?> {
        if (map.isEmpty() || !prop.isAssociation(TargetLevel.OBJECT) || !prop.targetType.isEntity) {
            return map
        }
        val targetIds = LinkedHashSet<Any>()
        if (prop.isReferenceList(TargetLevel.OBJECT)) {
            for (mapValue in map.values) {
                if (mapValue != null) {
                    for (targetId in mapValue as Collection<Any?>) {
                        if (targetId != null) {
                            targetIds.add(targetId)
                        }
                    }
                }
            }
        } else {
            for (targetId in map.values) {
                if (targetId != null) {
                    targetIds.add(targetId)
                }
            }
        }

        val noFilter = propFilter == null && globalFiler == null
        val targets: List<ImmutableSpi>
        if (noFilter) {
            targets = findTargets(targetIds)
        } else {
            targets = Queries.createQuery<ImmutableSpi>(
                sqlClient,
                prop.targetType,
                ExecutionPurpose.LOAD,
                FilterLevel.IGNORE_ALL
            ) { q, target ->
                val pkExpr = target.get<Any>(targetIdProp!!.name)
                q.where(pkExpr.`in`(targetIds))
                applyPropFilter(q, target, map.keys)
                applyGlobalFilter(q, target)
                q.select(
                    FetcherSelectionImpl(target as Table<ImmutableSpi>, path, fetcher!!)
                )
            }.execute(con)
        }

        if (targets.isEmpty()) {
            return LinkedHashMap<Any, Any?>()
        }

        val targetMap = HashMap<Any?, ImmutableSpi>((targets.size * 4 + 2) / 3)
        val targetIdPropId = prop.targetType.idProp.id
        for (target in targets) {
            targetMap[target.__get(targetIdPropId)] = target
        }

        val fetchedMap = LinkedHashMap<Any, Any?>((map.size * 4 + 2) / 3)
        if (noFilter && prop.isReferenceList(TargetLevel.ENTITY)) {
            for (e in map.entries) {
                val subCollection = e.value as Collection<Any?>?
                if (subCollection != null) {
                    val targetList = ArrayList<ImmutableSpi>(subCollection.size)
                    for (targetId in subCollection) {
                        val target = targetMap[targetId]
                        if (target != null) {
                            targetList.add(target)
                        }
                    }
                    fetchedMap[e.key] = targetList
                } else {
                    fetchedMap[e.key] = emptyList<ImmutableSpi>()
                }
            }
        } else if (!noFilter && prop.isReferenceList(TargetLevel.ENTITY)) {
            val identityMap = IdentityHashMap<ImmutableSpi, Any>()
            for (e in map.entries) {
                val subCollection = e.value as Collection<Any?>?
                if (subCollection != null) {
                    for (targetId in subCollection) {
                        val target = targetMap[targetId]
                        if (target != null) {
                            identityMap[target] = e.key
                        }
                    }
                }
            }
            for (target in targets) {
                val key = identityMap[target]
                if (key != null) {
                    var targetList = fetchedMap[key] as MutableList<Any?>?
                    if (targetList == null) {
                        val ids = map[key] as Collection<*>?
                        targetList = if (ids != null) {
                            ArrayList<Any?>(ids.size)
                        } else {
                            ArrayList<Any?>()
                        }
                        fetchedMap[key] = targetList
                    }
                    targetList.add(target)
                }
            }
        } else {
            for (e in map.entries) {
                val target = targetMap[e.value]
                if (target != null) {
                    fetchedMap[e.key] = target
                }
            }
        }
        return fetchedMap
    }

    private fun isUnreliableParentId(): Boolean {
        if (remote) {
            return false
        }
        if (rawValue) {
            return false
        }
        return !(storage as ColumnDefinition).isForeignKey ||
            globalFiler != null ||
            propFilter != null
    }

    companion object {

        /* For globalFilter is not null but not `Filter.Parameterized` */
        private val ILLEGAL_PARAMETERS: SortedMap<String, Any> =
            Collections.unmodifiableSortedMap(TreeMap<String, Any>())

        private fun standardParameterMap(parameters: SortedMap<String, Any>?): SortedMap<String, Any>? {
            if (parameters == null || parameters.isEmpty()) {
                return parameters
            }
            val hasNullValue = parameters.keys.any { parameters[it] == null }
            if (!hasNullValue) {
                return parameters
            }
            val withoutNullValueMap = TreeMap<String, Any>()
            for (key in parameters.keys) {
                val value = parameters[key]
                if (value != null) {
                    withoutNullValueMap[key] = value
                }
            }
            return withoutNullValueMap
        }
    }
}

private fun nullableTargetType(prop: ImmutableProp): ImmutableType? = prop.targetType
