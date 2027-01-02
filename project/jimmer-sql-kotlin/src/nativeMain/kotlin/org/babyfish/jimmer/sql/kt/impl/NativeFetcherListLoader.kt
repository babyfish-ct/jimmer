package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.InPredicate
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.kt.fetcher.impl.NativeFieldFilterDslImpl
import org.babyfish.jimmer.sql.kt.fetcher.impl.NativeFieldFilterImpl
import org.babyfish.jimmer.sql.kt.fetcher.impl.NativeObjectFieldFilterImpl
import org.babyfish.jimmer.sql.runtime.SqlConnection

internal object NativeFetcherListLoader {

    fun findBackProp(prop: ImmutableProp, targetType: ImmutableType, sourceType: ImmutableType): ImmutableProp? {
        // mappedBy on many-to-many points to the owning many-to-many, not a foreign key target property.
        if (prop.mappedBy != null && prop.mappedBy?.category == ImmutablePropCategory.REFERENCE) {
            return prop.mappedBy
        }
        return targetType.props.values.firstOrNull {
            it.category == ImmutablePropCategory.REFERENCE && it.targetType === sourceType
        }
    }

    fun process(
        runtime: NativeRuntime,
        con: SqlConnection?,
        plan: NativeEntityPlan,
        results: List<Any?>
    ): List<Any?> {
        var current = results
        if (plan.referenceFields.isNotEmpty()) {
            current = processReferences(runtime, con, plan, current)
        }
        for (listField in plan.listFields) {
            val prop = listField.prop
            val targetType = prop.targetType
            val sourceType = plan.type
            val exchange = runtime.configuration.microServiceExchange
            if (org.babyfish.jimmer.meta.immutablePropIsRemote(prop) && exchange != null) {
                val parentIds = current.mapNotNull { entityId(it, sourceType) }.distinct()
                var grouped: Map<Any, List<Any?>> = emptyMap()
                if (parentIds.isNotEmpty()) {
                    val childFetcher = listField.childFetcher ?: FetcherImpl<Any>(
                        @Suppress("UNCHECKED_CAST")
                        (targetType.kotlinClass as kotlin.reflect.KClass<Any>)
                    )
                    val hasMiddle = prop.middleTableName != null || prop.mappedBy?.middleTableName != null
                    if (hasMiddle) {
                        val meta = NativeAssociationMetadata.of(prop)
                        val context = SqlRenderContext(runtime.dialectName)
                        context.append("select tb_1_.").append(meta.sourceColumn)
                            .append(", tb_1_.").append(meta.targetColumn)
                            .append(" from ").append(meta.middleTable)
                            .append(" tb_1_ where tb_1_.").append(meta.sourceColumn)
                            .append(" in (")
                        parentIds.forEachIndexed { index, id ->
                            if (index != 0) context.append(", ")
                            context.bind(id, nativeDbType(sourceType.idProp))
                        }
                        context.append(")")
                        val sourceCore = NativeTableCore(null, sourceType, "tb_1_", false)
                        val targetCore = NativeTableCore(null, targetType, "tb_1_", false)
                        val columns = listOf(
                            NativeSelectColumn(
                                NativeColumnNode<Any>(sourceCore, sourceType.idProp, meta.sourceColumn),
                                sourceType.idProp
                            ),
                            NativeSelectColumn(
                                NativeColumnNode<Any>(targetCore, targetType.idProp, meta.targetColumn),
                                targetType.idProp
                            )
                        )
                        val rows = runtime.queryRows(con, context.buildCommand(), columns)
                        val mapping = rows.mapNotNull { row ->
                            val sourceId = row.getOrNull(0)
                            val targetId = row.getOrNull(1)
                            if (sourceId != null && targetId != null) sourceId to targetId else null
                        }
                        val targetIds = mapping.map { it.second }.distinct()
                        val fetched = if (targetIds.isEmpty()) emptyList() else {
                            exchange.findByIds(
                                prop.targetType.microServiceName!!,
                                targetIds,
                                childFetcher
                            )
                        }
                        val targetById = fetched.mapNotNull { entity ->
                            val id = entityId(entity, targetType) ?: return@mapNotNull null
                            id to (entity as Any?)
                        }.toMap()
                        grouped = mapping.groupBy({ it.first }, { it.second })
                            .mapValues { (_, ids) -> ids.mapNotNull { targetById[it] } }
                    } else if (prop.mappedBy != null) {
                        val tuples = exchange.findByAssociatedIds(
                            prop.targetType.microServiceName!!,
                            prop.mappedBy!!,
                            parentIds,
                            childFetcher
                        )
                        val result = linkedMapOf<Any, MutableList<Any?>>()
                        for (tuple in tuples) {
                            val sourceId = tuple._1 ?: continue
                            result.getOrPut(sourceId) { mutableListOf() }.add(tuple._2)
                        }
                        grouped = result
                    }
                }
                current = current.map { root ->
                    if (root == null) null else {
                        val id = entityId(root, sourceType)
                        val list = if (id != null) grouped[id] ?: emptyList() else emptyList()
                        attachList(sourceType, root, prop, list)
                    }
                }
                continue
            }
            val backProp = findBackProp(prop, targetType, sourceType)
            val hasMiddle = prop.middleTableName != null || prop.mappedBy?.middleTableName != null
            if (backProp == null && !hasMiddle) continue
            val parentIds = current.mapNotNull { entityId(it, sourceType) }.distinct()
            val grouped: Map<Any, List<Any?>> = if (parentIds.isEmpty()) emptyMap() else {
                queryChildren(
                    runtime,
                    con,
                    targetType,
                    backProp,
                    sourceType,
                    listField.childFetcher,
                    parentIds,
                    prop,
                    listField.filter
                )
            }
            current = current.map { root ->
                if (root == null) null else {
                    val id = entityId(root, sourceType)
                    val list = if (id != null) grouped[id] ?: emptyList() else emptyList()
                    attachList(sourceType, root, prop, list)
                }
            }
        }
        return current
    }

    private fun processReferences(
        runtime: NativeRuntime,
        con: SqlConnection?,
        plan: NativeEntityPlan,
        results: List<Any?>
    ): List<Any?> {
        var current = results
        for (reference in plan.referenceFields) {
            val prop = reference.prop
            val targetType = prop.targetType
            val ids = current.mapNotNull { referenceId(it, prop) }.distinct()
            val exchange = runtime.configuration.microServiceExchange
            val loaded: Map<Any, Any?> = if (ids.isEmpty()) {
                emptyMap()
            } else if (org.babyfish.jimmer.meta.immutablePropIsRemote(prop) && exchange != null) {
                val childFetcher = reference.childFetcher ?: FetcherImpl<Any>(
                    @Suppress("UNCHECKED_CAST")
                    (targetType.kotlinClass as kotlin.reflect.KClass<Any>)
                )
                exchange.findByIds(
                    prop.targetType.microServiceName!!,
                    ids,
                    childFetcher
                ).mapNotNull { entity ->
                    entityId(entity, targetType)?.let { it to (entity as Any?) }
                }.toMap()
            } else {
                loadByIds(
                    runtime,
                    con,
                    targetType,
                    reference.childFetcher,
                    ids,
                    reference.rawId
                ).mapNotNull { entity ->
                    entityId(entity, targetType)?.let { it to entity }
                }.toMap()
            }
            current = current.map { root ->
                if (root == null) {
                    null
                } else {
                    val id = referenceId(root, prop)
                    val value = if (id == null) null else loaded[id]
                    Internal.produce(
                        plan.type,
                        root,
                        true,
                        DraftConsumer<Any> { draft ->
                            val spi = draft as DraftSpi
                            spi.__set(prop.id, value)
                            spi.__show(prop.id, true)
                            nativeIdViewPropOf(prop)?.let { spi.__show(it.id, false) }
                        }
                    )
                }
            }
        }
        return current
    }

    private fun loadByIds(
        runtime: NativeRuntime,
        con: SqlConnection?,
        targetType: ImmutableType,
        childFetcher: Fetcher<*>?,
        ids: Collection<Any>,
        rawId: Boolean
    ): List<Any?> {
        val client = runtime.ksqlClient as? NativeKSqlClientImpl
        if (!rawId && client != null && cacheEligible(childFetcher)) {
            val cache = client.rawCaches.getObjectCache<Any, Any>(targetType)
            if (cache != null) {
                return loadByIdsWithObjectCache(
                    runtime,
                    con,
                    client.javaClient,
                    cache,
                    targetType,
                    childFetcher,
                    ids
                )
            }
        }
        return loadByIdsUncached(runtime, con, targetType, childFetcher, ids, rawId)
    }

    private fun cacheEligible(fetcher: Fetcher<*>?): Boolean {
        if (fetcher == null) return true
        for (field in fetcher.fieldMap.values) {
            val prop = field.prop
            if (prop.isFormula || prop.isTransient) return false
            if (prop.category == ImmutablePropCategory.REFERENCE ||
                prop.category == ImmutablePropCategory.REFERENCE_LIST ||
                prop.isNativeEmbedded()
            ) {
                return false
            }
        }
        return true
    }

    private fun allScalarFetcher(targetType: ImmutableType): Fetcher<Any> {
        var fetcher: Fetcher<Any> = FetcherImpl<Any>(
            @Suppress("UNCHECKED_CAST")
            (targetType.kotlinClass as kotlin.reflect.KClass<Any>)
        )
        for (prop in targetType.props.values) {
            if (prop.isFormula || prop.isTransient) continue
            if (prop.category == ImmutablePropCategory.REFERENCE ||
                prop.category == ImmutablePropCategory.REFERENCE_LIST
            ) {
                continue
            }
            if (prop.category == ImmutablePropCategory.SCALAR_LIST &&
                isNativeIdViewProp(prop)
            ) {
                continue
            }
            fetcher = fetcher.add(prop.name)
        }
        return fetcher
    }

    private fun loadByIdsWithObjectCache(
        runtime: NativeRuntime,
        con: SqlConnection?,
        sqlClient: org.babyfish.jimmer.sql.SqlClient,
        cache: org.babyfish.jimmer.sql.cache.Cache<Any, Any>,
        targetType: ImmutableType,
        childFetcher: Fetcher<*>?,
        ids: Collection<Any>
    ): List<Any?> {
        val idList = ids.map { it as Any }.distinct()
        val allFetcher = allScalarFetcher(targetType)
        fun withConnection(connection: SqlConnection): Map<Any, Any> {
            val loader = CacheLoader<Any, Any> { keys ->
                val loaded = loadByIdsUncached(
                    runtime,
                    connection,
                    targetType,
                    allFetcher,
                    keys.toList(),
                    false
                )
                val map = linkedMapOf<Any, Any>()
                for (entity in loaded) {
                    val id = entityId(entity, targetType) ?: continue
                    if (entity != null) map[id] = entity
                }
                map
            }
            val env = CacheEnvironment<Any, Any>(sqlClient, connection, loader, false)
            return cache.getAll(idList, env)
        }
        val values = runtime.useConnection(con) { db ->
            withConnection(db)
        }
        return idList.mapNotNull { id ->
            val entity = values[id] ?: return@mapNotNull null
            if (childFetcher == null) entity else projectCachedEntity(entity, targetType, childFetcher)
        }
    }

    private fun projectCachedEntity(
        entity: Any,
        targetType: ImmutableType,
        fetcher: Fetcher<*>
    ): Any {
        val selected = mutableSetOf<PropId>()
        selected.add(targetType.idProp.id)
        for (field in fetcher.fieldMap.values) {
            selected.add(field.prop.id)
        }
        if (targetType.props.values.all { it.id in selected }) return entity
        return Internal.produce(
            targetType,
            entity,
            true,
            DraftConsumer<Any> { draft ->
                val spi = draft as DraftSpi
                for (prop in targetType.props.values) {
                    spi.__show(prop.id, prop.id in selected)
                }
            }
        ) as Any
    }

    private fun loadByIdsUncached(
        runtime: NativeRuntime,
        con: SqlConnection?,
        targetType: ImmutableType,
        childFetcher: Fetcher<*>?,
        ids: Collection<Any>,
        rawId: Boolean
    ): List<Any?> {
        val alias = "tb_1_"
        val targetCore = NativeTableCore(null, targetType, alias, false, true)
        val scope = NativeQueryScope(runtime, targetCore)
        targetCore.scope = scope
        scope.aliasCounter = 1
        val columns = mutableListOf<NativeSelectColumn>()
        val effectiveFetcher = childFetcher ?: FetcherImpl<Any>(
            @Suppress("UNCHECKED_CAST")
            (targetType.kotlinClass as kotlin.reflect.KClass<Any>)
        )
        val plan = NativeEntityPlanBuilder.build(scope, targetType, targetCore, effectiveFetcher, columns)
        val builder = SelectQueryBuilder(columns.map { it.node }, runtime.dialectName)
        builder.from(nativeTableName(targetCore.physicalType), alias)
        val entityFilterPredicates = if (!rawId) {
            collectEntityFilterPredicates(runtime, scope, targetCore, targetType)
        } else {
            emptyList()
        }
        for (join in scope.joins) {
            builder.join(
                nativeTableName(join.target.physicalType),
                join.target.alias,
                if (join.outer) org.babyfish.jimmer.sql.ast.expr.JoinKind.LEFT
                else org.babyfish.jimmer.sql.ast.expr.JoinKind.INNER,
                join.condition
            )
        }
        val idProp = targetType.idProp
        val idNode = NativeColumnNode<Any>(targetCore, idProp, nativeColumnName(idProp))
        if (ids.size == 1) {
            builder.where(
                ComparisonPredicate(
                    idNode,
                    org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                    ConstantExpression(ids.first(), nativeDbType(idProp))
                )
            )
        } else {
            builder.where(
                InPredicate(
                    idNode,
                    ids.map { ConstantExpression<Any>(it, nativeDbType(idProp)) }
                )
            )
        }
        for (filterPredicate in entityFilterPredicates) {
            builder.where(filterPredicate)
        }
        val command = builder.build()
        val rows = runtime.queryRows(con, command, columns)
        val decoded = rows.map { row -> plan.decode(row) }
        return process(runtime, con, plan, decoded)
    }

    private fun referenceId(entity: Any?, prop: ImmutableProp): Any? {
        val spi = entity as? ImmutableSpi ?: return null
        if (!spi.__isLoaded(prop.id)) return null
        val reference = spi.__get(prop.id) as? ImmutableSpi ?: return null
        val idProp = reference.__type().idProp
        if (!reference.__isLoaded(idProp.id)) return null
        return reference.__get(idProp.id)
    }

    private fun entityId(entity: Any?, type: ImmutableType): Any? {
        val spi = entity as? ImmutableSpi ?: return null
        val idProp = type.idProp
        if (!spi.__isLoaded(idProp.id)) return null
        return spi.__get(idProp.id)
    }

    private fun attachList(sourceType: ImmutableType, root: Any, prop: ImmutableProp, list: List<Any?>): Any? {
        return Internal.produce(
            sourceType,
            root,
            true,
            DraftConsumer<Any> { draft ->
                (draft as DraftSpi).__set(prop.id, list)
            }
        )
    }

    fun queryChildren(
        runtime: NativeRuntime,
        con: SqlConnection?,
        targetType: ImmutableType,
        backProp: ImmutableProp?,
        sourceType: ImmutableType,
        childFetcher: Fetcher<*>?,
        parentIds: Collection<Any>,
        associationProp: ImmutableProp? = null,
        filter: FieldFilter<*>? = null,
        forceIncludeParentId: Boolean = false,
        includeAllScalar: Boolean = false
    ): Map<Any, List<Any?>> {
        val alias = "tb_1_"
        val targetCore = NativeTableCore(null, targetType, alias, false, true)
        val scope = NativeQueryScope(runtime, targetCore)
        targetCore.scope = scope
        scope.aliasCounter = 1
        val columns = mutableListOf<NativeSelectColumn>()
        val includeParentIdColumn = parentIds.size > 1 || forceIncludeParentId
        var fkIndex = -1
        val fkNode: NativeColumnNode<Any>?
        var middleSource: org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>? = null
        val meta: NativeAssociationMetadata?
        if (backProp != null) {
            fkNode = NativeColumnNode(targetCore, sourceType.idProp, nativeAssociationColumnName(backProp))
            middleSource = null
            meta = null
            if (parentIds.size > 1) {
                fkIndex = columns.size
                columns.add(NativeSelectColumn(fkNode, sourceType.idProp))
            }
        } else {
            val prop = associationProp ?: return emptyMap()
            val resolved = NativeAssociationMetadata.of(prop)
            meta = resolved
            fkNode = null
        }
        val effectiveFetcher: Fetcher<*> = childFetcher ?: run {
            var fetcher: Fetcher<Any> = FetcherImpl(
                @Suppress("UNCHECKED_CAST")
                (targetType.kotlinClass as kotlin.reflect.KClass<Any>)
            )
            if (includeAllScalar) {
                for (prop in targetType.props.values) {
                    if (prop.isFormula || prop.isTransient) continue
                    if (prop.category == ImmutablePropCategory.REFERENCE ||
                        prop.category == ImmutablePropCategory.REFERENCE_LIST
                    ) {
                        continue
                    }
                    if (prop.category == ImmutablePropCategory.SCALAR_LIST &&
                        isNativeIdViewProp(prop)
                    ) {
                        continue
                    }
                    fetcher = fetcher.add(prop.name)
                }
            }
            fetcher
        }
        val plan = NativeEntityPlanBuilder.build(scope, targetType, targetCore, effectiveFetcher, columns)
        if (backProp == null) {
            val prop = associationProp!!
            val resolved = NativeAssociationMetadata.of(prop)
            middleSource = org.babyfish.jimmer.sql.ast.expr.ColumnExpression("m.${resolved.sourceColumn}")
            if (parentIds.size > 1) {
                fkIndex = columns.size
                columns.add(NativeSelectColumn(middleSource, sourceType.idProp))
            }
        } else {
            middleSource = null
        }
        if (includeParentIdColumn && fkIndex < 0) {
            fkIndex = columns.size
            if (fkNode != null) {
                columns.add(NativeSelectColumn(fkNode, sourceType.idProp))
            } else if (middleSource != null) {
                columns.add(NativeSelectColumn(middleSource, sourceType.idProp))
            }
        }
        val builder = SelectQueryBuilder(columns.map { it.node }, runtime.dialectName)
        if (backProp != null && fkNode != null) {
            builder.from(nativeTableName(targetCore.physicalType), alias)
        } else if (meta != null && middleSource != null) {
            val middleTarget = org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>("m.${meta.targetColumn}")
            builder.from(nativeTableName(targetCore.physicalType), alias)
            builder.join(
                meta.middleTable,
                "m",
                org.babyfish.jimmer.sql.ast.expr.JoinKind.INNER,
                ComparisonPredicate(
                    middleTarget,
                    org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                    NativeColumnNode<Any>(targetCore, targetType.idProp, nativeColumnName(targetType.idProp))
                )
            )
        }
        if (fkNode != null) {
            if (parentIds.size == 1) {
                builder.where(
                    ComparisonPredicate(
                        fkNode,
                        org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                        ConstantExpression(parentIds.first())
                    )
                )
            } else {
                builder.where(InPredicate(fkNode, parentIds.map { ConstantExpression<Any>(it) }))
            }
        } else if (middleSource != null) {
            if (parentIds.size == 1) {
                builder.where(
                    ComparisonPredicate(
                        middleSource,
                        org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                        ConstantExpression(parentIds.first())
                    )
                )
            } else {
                builder.where(InPredicate(middleSource, parentIds.map { ConstantExpression<Any>(it) }))
            }
        }
        if (filter != null) {
            @Suppress("UNCHECKED_CAST")
            val dsl = NativeFieldFilterDslImpl<Any>(runtime, scope, targetCore)
            when (filter) {
                is NativeFieldFilterImpl<*> ->
                    (filter as NativeFieldFilterImpl<Any>).applyTo(dsl)
                is NativeObjectFieldFilterImpl<*> ->
                    (filter as NativeObjectFieldFilterImpl<Any>).applyTo(dsl)
                else -> throw UnsupportedOperationException("Unsupported field filter on Kotlin/Native")
            }
            for (predicate in dsl.predicates) {
                builder.where(predicate)
            }
            for (order in dsl.orders) {
                builder.orderBy(order.expression, order.descending, order.nullsFirst)
            }
        }
        for (filterPredicate in collectEntityFilterPredicates(
            runtime,
            scope,
            targetCore,
            targetType
        )) {
            builder.where(filterPredicate)
        }
        for (join in scope.joins) {
            builder.join(
                nativeTableName(join.target.physicalType),
                join.target.alias,
                if (join.outer) org.babyfish.jimmer.sql.ast.expr.JoinKind.LEFT
                else org.babyfish.jimmer.sql.ast.expr.JoinKind.INNER,
                join.condition
            )
        }
        val command = builder.build()
        val rows = runtime.queryRows(con, command, columns)
        val decodedChildren = rows.map { row -> plan.decode(row) }
        val children = if (plan.referenceFields.isEmpty() && plan.listFields.isEmpty()) {
            decodedChildren
        } else {
            process(runtime, con, plan, decodedChildren)
        }
        val grouped = linkedMapOf<Any, MutableList<Any?>>()
        if (!includeParentIdColumn) {
            val parentId = parentIds.firstOrNull() ?: return grouped
            grouped[parentId] = children.toMutableList()
            return grouped
        }
        for (index in rows.indices) {
            val parentId = rows[index].getOrNull(fkIndex) ?: continue
            val child = children.getOrNull(index) ?: continue
            grouped.getOrPut(parentId) { mutableListOf() }.add(child)
        }
        return grouped
    }
}
