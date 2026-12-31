package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.Reader
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.sql.ResultSet
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Objects

class EntityInvestigator(
    private val rowCounts: IntArray,
    private val ctx: SaveContext,
    private val shape: Shape,
    private val entities: Collection<DraftSpi>,
    private val updatable: Boolean
) {

    private val idProp: ImmutableProp = ctx.path.type.idProp

    private val keyMatcher: KeyMatcher = ctx.options.getKeyMatcher(ctx.path.type)

    private val idFetcherMap: MutableMap<ImmutableType, Fetcher<ImmutableSpi>> = HashMap()

    private val missedProps: List<ImmutableProp> =
        keyMatcher.missedProps(shape.getterMap.keys)

    private val isIdMissed: Boolean =
        shape.idGetters.isEmpty() &&
            ctx.options.sqlClient.generatorContext.getIdGenerator(shape.type) is IdentityIdGenerator

    private val primaryGroup: KeyMatcher.Group? =
        if (isIdMissed) keyMatcher.match(shape.getterMap.keys) else null

    private val uncheckedGroupName: String? =
        if (isIdMissed && updatable) primaryGroup?.name else null

    fun investigate(): Exception? {
        val dialect = ctx.options.sqlClient.dialect
        if (dialect.isBatchDumb() || dialect.isBatchUpdateExceptionUnreliable()) {
            fillMissedProps(entities)
            val translated = translateAll()
            if (translated != null) {
                return translated
            }
        } else {
            if (rowCounts.size >= 10) {
                var failedCount = 0
                for (rowCount in rowCounts) {
                    if (rowCount < 0 && ++failedCount >= 10) {
                        return translateAll()
                    }
                }
            }
            var index = 0
            for (entity in entities) {
                if (index >= rowCounts.size || rowCounts[index++] < 0) {
                    fillMissedProps(Collections.singletonList(entity))
                    val translated = translateOne(entity)
                    if (translated != null) {
                        return translated
                    }
                }
            }
        }
        return null
    }

    private fun fillMissedProps(drafts: Collection<DraftSpi>): List<ImmutableProp> {
        if (missedProps.isEmpty()) {
            return Collections.emptyList()
        }
        if (!isIdMissed) {
            val idPropId = idProp.id
            val rowMap = Rows.findMapByIds(
                ctx,
                QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                idFetcherWithMissedProps(missedProps),
                drafts
            )
            for (draft in drafts) {
                if (draft.__isLoaded(idPropId)) {
                    val row = (rowMap as Map<Any?, ImmutableSpi>)[draft.__get(idPropId)]
                    if (row != null) {
                        for (missedProp in missedProps) {
                            val missedPropId = missedProp.id
                            draft.__set(missedPropId, row.__get(missedPropId))
                        }
                    }
                }
            }
        } else {
            val group = keyMatcher.match(shape.getterMap.keys) ?: return Collections.emptyList()
            val mapByKeys = Rows.findMapByKeys(
                ctx,
                QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                keyFetcher(group.props, missedProps),
                drafts,
                keyMatcher.getGroup(group.name)
            )
            if (mapByKeys.isNotEmpty()) {
                val rowMap = mapByKeys.values.iterator().next() as Map<Any?, ImmutableSpi>
                for (draft in drafts) {
                    val key = Keys.matchingKeyOf(draft, group.props)
                    val row = rowMap[key]
                    if (row != null) {
                        for (missedProp in missedProps) {
                            val missedPropId = missedProp.id
                            draft.__set(missedPropId, row.__get(missedPropId))
                        }
                    }
                }
            }
        }
        return missedProps
    }

    private fun translateOne(entity: DraftSpi): Exception? {
        val idPropId = idProp.id
        if (!updatable && !isIdMissed) {
            if (findExistingIds(Collections.singletonList(entity)).isNotEmpty()) {
                return ctx.createConflictId(idProp, entity.__get(idPropId))
            }
        }
        for ((groupName, keyProps) in keyMatcher.toMap()) {
            if (groupName == uncheckedGroupName) {
                continue
            }
            if (keyProps.isNotEmpty() &&
                containsAny(shape.getterMap.keys, keyProps) &&
                (!updatable || !isIdMissed || primaryGroup != null)
            ) {
                val rowsMap = Rows.findByKeys(
                    ctx,
                    QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                    idFetcherWithMissedProps(primaryGroup?.props),
                    Collections.singletonList(entity),
                    keyMatcher.getGroup(groupName)
                )
                if (rowsMap.isNotEmpty()) {
                    val rows = rowsMap.values.iterator().next()
                    if (rows.isNotEmpty()) {
                        val row = rows.iterator().next()
                        if (!isSameIdentifier(entity, row, idPropId, primaryGroup)) {
                            return ctx.createConflictKey(keyProps, Keys.keyOf(entity, keyProps))
                        }
                    }
                }
            }
        }
        for (prop in entity.__type().props.values) {
            val propId = prop.id
            if (entity.__isLoaded(propId) &&
                prop.isColumnDefinition &&
                prop.isTargetForeignKeyReal(ctx.options.sqlClient.metadataStrategy) &&
                prop.isReference(TargetLevel.PERSISTENT) &&
                !prop.isRemote &&
                !ctx.options.isAutoCheckingProp(prop)
            ) {
                val associatedObject = entity.__get(propId) ?: continue
                val associatedIdPropId = prop.targetType.idProp.id
                val associatedSpi = associatedObject as ImmutableSpi
                if (!associatedSpi.__isLoaded(associatedIdPropId)) {
                    continue
                }
                val associatedId = associatedSpi.__get(associatedIdPropId)
                val rows = Rows.findRows(
                    ctx.prop(prop),
                    QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                    idFetcher(prop.targetType)
                ) { q, t ->
                    q.where(t.getId<Any?>().eq(associatedId))
                }
                if (rows.isEmpty()) {
                    return ctx.prop(prop).createIllegalTargetId(Collections.singleton(associatedId))
                }
            }
        }
        return null
    }

    private fun translateAll(): Exception? {
        if (!updatable && !isIdMissed) {
            val idPropId = idProp.id
            val existingIds = findExistingIds(entities)
            for (entity in entities) {
                val id = entity.__get(idPropId)
                if (!existingIds.add(id)) {
                    return ctx.createConflictId(idProp, id)
                }
            }
        }
        for ((groupName, keyProps) in keyMatcher.toMap()) {
            if (groupName == uncheckedGroupName) {
                continue
            }
            if (keyProps.isNotEmpty() &&
                containsAny(shape.getterMap.keys, keyProps) &&
                (!updatable || !isIdMissed || primaryGroup != null)
            ) {
                val mapByKeys = Rows.findMapByKeys(
                    ctx,
                    QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                    keyFetcher(keyProps, primaryGroup?.props),
                    entities,
                    keyMatcher.getGroup(groupName)
                )
                if (mapByKeys.isEmpty()) {
                    continue
                }
                val rowMap = mapByKeys.values.iterator().next() as MutableMap<Any?, ImmutableSpi>
                if (rowMap.isEmpty()) {
                    continue
                }
                val idPropId = idProp.id
                for (entity in entities) {
                    val key = Keys.matchingKeyOf(entity, keyProps)
                    val row = rowMap[key]
                    if (row != null) {
                        if (!isSameIdentifier(entity, row, idPropId, primaryGroup)) {
                            return ctx.createConflictKey(keyProps, Keys.keyOf(entity, keyProps))
                        }
                    } else {
                        rowMap[key] = entity
                    }
                }
            }
        }
        val targetIdMultiMap = LinkedHashMap<ImmutableProp, MutableSet<Any?>>()
        for (entity in entities) {
            for (prop in entity.__type().props.values) {
                val propId = prop.id
                if (entity.__isLoaded(propId) &&
                    prop.isColumnDefinition &&
                    prop.isTargetForeignKeyReal(ctx.options.sqlClient.metadataStrategy) &&
                    prop.isReference(TargetLevel.PERSISTENT) &&
                    !prop.isRemote &&
                    !ctx.options.isAutoCheckingProp(prop)
                ) {
                    val associatedObject = entity.__get(propId) ?: continue
                    val targetIdPropId = prop.targetType.idProp.id
                    val associatedSpi = associatedObject as ImmutableSpi
                    if (!associatedSpi.__isLoaded(targetIdPropId)) {
                        continue
                    }
                    val associatedId = associatedSpi.__get(targetIdPropId)
                    targetIdMultiMap
                        .computeIfAbsent(prop) { LinkedHashSet() }
                        .add(associatedId)
                }
            }
        }
        for ((prop, associatedIds) in targetIdMultiMap) {
            val rows = Rows.findRows(
                ctx.prop(prop),
                QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                idFetcher(prop.targetType)
            ) { q, t ->
                q.where(t.getId<Any?>().`in`(associatedIds))
            }
            val targetIdPropId = prop.targetType.idProp.id
            val existingTargetIds = HashSet<Any?>((rows.size * 4 + 2) / 3)
            for (row in rows) {
                existingTargetIds.add(row.__get(targetIdPropId))
            }
            for (associatedId in associatedIds) {
                if (!existingTargetIds.contains(associatedId)) {
                    return ctx.prop(prop).createIllegalTargetId(Collections.singleton(associatedId))
                }
            }
        }
        return null
    }

    private fun isSameIdentifier(
        entity: ImmutableSpi,
        row: ImmutableSpi,
        idPropId: PropId,
        primaryGroup: KeyMatcher.Group?
    ): Boolean {
        if (!updatable) {
            return false
        }
        if (primaryGroup != null) {
            return Objects.equals(
                Keys.matchingKeyOf(entity, primaryGroup.props),
                Keys.matchingKeyOf(row, primaryGroup.props)
            )
        }
        return entity.__get(idPropId)!!.equals(row.__get(idPropId))
    }

    private fun findExistingIds(entities: Collection<ImmutableSpi>): MutableSet<Any?> {
        val tableType = shape.type
        if (tableType.inheritanceInfo == null) {
            return HashSet<Any?>(
                Rows.findMapByIds(
                    ctx,
                    QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,
                    idFetcher(),
                    entities
                ).keys
            )
        }
        // Investigate the physical table whose INSERT failed. An entity query can
        // find a newly inserted JOINED root row even when the child row is absent,
        // or hide a real root PK conflict behind a subtype discriminator predicate.
        val sqlClient = ctx.options.sqlClient
        val ids = LinkedHashSet<Any?>()
        for (entity in entities) {
            ids.add(entity.__get(idProp.id))
        }
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.sql("select ")
            .definition(idProp.getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!)
            .sql(" from ")
            .sql(tableType.getTableName(sqlClient.metadataStrategy))
            .sql(" where ")
        ComparisonPredicates.renderIn(false, ValueGetter.valueGetters(sqlClient, idProp), ids, builder)
        val tuple = builder.build()
        val reader = sqlClient.getReader(idProp)!!
        return sqlClient.executor.execute(Executor.Args<MutableSet<Any?>>(
            sqlClient,
            ctx.con,
            tuple._1,
            tuple._2,
            tuple._3,
            ExecutionPurpose.command(QueryReason.INVESTIGATE_CONSTRAINT_VIOLATION_ERROR),
            ctx.options.exceptionTranslator,
            null
        ) { stmt, _ ->
            val existingIds = HashSet<Any?>()
            val readerContext = Reader.Context(null, sqlClient)
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    readerContext.resetCol()
                    existingIds.add(reader.read(rs, readerContext))
                }
            }
            existingIds
        })
    }

    private fun idFetcher(): Fetcher<ImmutableSpi> =
        idFetcher(ctx.path.type)

    @Suppress("UNCHECKED_CAST")
    private fun idFetcher(type: ImmutableType): Fetcher<ImmutableSpi> =
        idFetcherMap.computeIfAbsent(
            type
        ) { t ->
            FetcherImpl(t.javaClass as Class<ImmutableSpi>)
        }

    private fun idFetcherWithMissedProps(missedProps: Iterable<ImmutableProp>?): Fetcher<ImmutableSpi> {
        var fetcher = idFetcher()
        if (missedProps != null) {
            for (missedProp in missedProps) {
                fetcher = if (missedProp.isReference(TargetLevel.ENTITY)) {
                    fetcher.add(missedProp.name, IdOnlyFetchType.RAW)
                } else {
                    fetcher.add(missedProp.name)
                }
            }
        }
        return fetcher
    }

    @Suppress("UNCHECKED_CAST")
    private fun keyFetcher(keyProps: Set<ImmutableProp>): Fetcher<ImmutableSpi> {
        var fetcher: Fetcher<ImmutableSpi> =
            FetcherImpl(ctx.path.type.javaClass as Class<ImmutableSpi>)
        for (keyProp in keyProps) {
            fetcher = if (keyProp.isReference(TargetLevel.ENTITY)) {
                fetcher.add(keyProp.name, IdOnlyFetchType.RAW)
            } else {
                fetcher.add(keyProp.name)
            }
        }
        return fetcher
    }

    private fun keyFetcher(
        keyProps: Set<ImmutableProp>,
        missedProps: Iterable<ImmutableProp>?
    ): Fetcher<ImmutableSpi> {
        var fetcher = keyFetcher(keyProps)
        if (missedProps != null) {
            for (missedProp in missedProps) {
                fetcher = if (missedProp.isReference(TargetLevel.ENTITY)) {
                    fetcher.add(missedProp.name, IdOnlyFetchType.RAW)
                } else {
                    fetcher.add(missedProp.name)
                }
            }
        }
        return fetcher
    }

    private fun containsAny(a: Collection<*>, b: Collection<*>): Boolean {
        for (be in b) {
            if (a.contains(be)) {
                return true
            }
        }
        return false
    }
}
