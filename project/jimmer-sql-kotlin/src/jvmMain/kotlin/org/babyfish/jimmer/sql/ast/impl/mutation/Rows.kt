package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.Queries
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.query.MutableQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.function.BiConsumer

object Rows {

    @JvmStatic
    fun findMapByIds(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        rows: Collection<ImmutableSpi>
    ): MutableMap<Any?, ImmutableSpi> {
        val entities = findByIds(ctx, queryReason, fetcher, rows)
        if (entities.isEmpty()) {
            return HashMap()
        }
        val idPropId = ctx.path.type.idProp!!.id
        val map = LinkedHashMap<Any?, ImmutableSpi>((entities.size * 4 + 2) / 3)
        for (entity in entities) {
            map[entity.__get(idPropId)] = entity
        }
        return map
    }

    @JvmStatic
    fun findByIds(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        rows: Collection<ImmutableSpi>
    ): List<ImmutableSpi> {
        val idPropId = ctx.path.type.idProp!!.id
        val ids = LinkedHashSet<Any?>((rows.size * 4 + 2) / 3)
        for (row in rows) {
            if (row.__isLoaded(idPropId)) {
                ids.add(row.__get(idPropId))
            }
        }
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findRows(ctx, queryReason, fetcher) { q, t ->
            q.where(t.getId<Any?>().`in`(ids))
        }
    }

    @JvmStatic
    fun findMapByKeys(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        rows: Collection<ImmutableSpi>
    ): Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>> {
        return findMapByKeys(
            ctx,
            queryReason,
            fetcher,
            rows,
            null
        )
    }

    @JvmStatic
    fun findMapByKeys(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        rows: Collection<ImmutableSpi>,
        fixedGroup: KeyMatcher.Group?
    ): Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>> {
        val entityMap = findByKeys(
            ctx,
            queryReason,
            fetcher,
            rows,
            fixedGroup
        )
        if (entityMap.isEmpty()) {
            return HashMap()
        }
        val resultMap = LinkedHashMap<KeyMatcher.Group, MutableMap<Any?, ImmutableSpi>>((entityMap.size * 4 + 2) / 3)
        for ((group, spis) in entityMap) {
            val keyMap = LinkedHashMap<Any?, ImmutableSpi>((rows.size * 4 + 2) / 3)
            for (spi in spis) {
                val key = Keys.matchingKeyOf(spi, group.props)
                val conflictEntity = keyMap.put(key, spi)
                if (conflictEntity != null) {
                    throw ctx.createConflictKey(group.props, Keys.keyOf(spi, group.props))
                }
            }
            for (otherGroup in entityMap.keys) {
                if (group.name != otherGroup.name) {
                    val keys = HashSet<Any?>()
                    for (spi in spis) {
                        val key = Keys.matchingKeyOf(spi, otherGroup.props)
                        if (!keys.add(key)) {
                            throw ctx.createConflictKey(otherGroup.props, Keys.keyOf(spi, otherGroup.props))
                        }
                    }
                }
            }
            resultMap[group] = keyMap
        }
        return resultMap
    }

    @JvmStatic
    fun findByKeys(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        rows: Collection<ImmutableSpi>,
        fixedGroup: KeyMatcher.Group?
    ): Map<KeyMatcher.Group, List<ImmutableSpi>> {
        if (rows.isEmpty()) {
            return emptyMap()
        }
        var currentFetcher = fetcher
        val activeStateProp = MutationKeys.activeStateKeyProp(ctx.path.type)
        if (activeStateProp != null) {
            currentFetcher = currentFetcher.add(activeStateProp.name)
        }
        val keyMatcher = ctx.options.getKeyMatcher(ctx.path.type)
        if (keyMatcher.toMap().size == 1 || fixedGroup != null) {
            var fixed = fixedGroup
            if (fixed == null) {
                fixed = keyMatcher.getGroup(
                    keyMatcher.toMap().keys.iterator().next()
                )
            }
            val group = fixed!!
            val keyProps = MutationKeys.matchingKeyProps(ctx.path.type, group.props)
            val keys = LinkedHashSet<Any?>((rows.size * 4 + 2) / 3)
            // Record missing non-null key prop
            val missingKeyProps = ArrayList<String>()
            val processedSpiIds = HashSet<String>()

            for (spi in rows) {
                var unloaded = false
                val spiMissingProps = ArrayList<String>()

                for (keyProp in keyProps) {
                    if (!isLoaded(spi, keyProp)) {
                        unloaded = true
                        if (!keyProp.isNullable) {
                            //  Add missing non-null key prop name
                            spiMissingProps.add(keyProp.name)
                        }
                    }
                }

                if (!unloaded) {
                    keys.add(Keys.matchingKeyOf(spi, keyProps))
                } else {
                    // Add the current missing non-null key prop of the SPI object
                    val spiId = spi.__type().javaClass.simpleName
                    if (!processedSpiIds.contains(spiId)) {
                        processedSpiIds.add(spiId)
                        missingKeyProps.add(
                            String.format(
                                "[%s]Missing Nonnull key : %s",
                                spiId,
                                spiMissingProps.joinToString(", ")
                            )
                        )
                    }
                }
            }
            if (keys.isEmpty()) {
                // If there is no valid key and there is a missing non-empty key attribute, a detailed exception is thrown.
                if (missingKeyProps.isNotEmpty()) {
                    throw IllegalStateException(
                        missingKeyProps.joinToString("; ")
                    )
                }

                return emptyMap()
            }
            return java.util.Collections.singletonMap(
                group,
                findByKeys(
                    ctx,
                    queryReason,
                    currentFetcher,
                    keyProps,
                    keys
                )
            )
        }
        val keyMultiMap = LinkedHashMap<KeyMatcher.Group, MutableSet<Any?>>()
        for (spi in rows) {
            val group = keyMatcher.match(spi)
            if (group == null) {
                ctx.throwNeitherIdNorKey(ctx.path.type, keyMatcher.toMap().values.iterator().next())
                continue
            }
            keyMultiMap
                .computeIfAbsent(group) { LinkedHashSet() }
                .add(Keys.matchingKeyOf(spi, group.props))
        }
        if (keyMultiMap.isEmpty()) {
            return emptyMap()
        }
        val resultMap = LinkedHashMap<KeyMatcher.Group, List<ImmutableSpi>>()
        for ((group, keys) in keyMultiMap) {
            val list = findByKeys(
                ctx,
                queryReason,
                currentFetcher,
                group.props,
                keys
            )
            resultMap[group] = list
        }
        return resultMap
    }

    private fun isLoaded(spi: ImmutableSpi, prop: ImmutableProp): Boolean {
        return spi.__isLoaded(prop.id) ||
            prop.isLogicalDeleted ||
            prop.isDiscriminator && ImmutableObjects.getDiscriminator(spi) != null
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun findRows(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        block: BiConsumer<MutableQuery, Table<*>>
    ): List<ImmutableSpi> {
        val type = ctx.path.type
        val options = ctx.options
        return Internal.requiresNewDraftContext<List<ImmutableSpi>> { draftContext ->
            val list: List<ImmutableSpi> = Queries.createQuery(
                options.sqlClient,
                type,
                ExecutionPurpose.command(queryReason),
                FilterLevel.IGNORE_USER_FILTERS
            ) { q, table ->
                block.accept(q, table)
                if (ctx.trigger != null) {
                    q.select(table as Table<ImmutableSpi>)
                } else {
                    q.select(
                        (table as Table<ImmutableSpi>).fetch(fetcher)
                    )
                }
            }.forUpdate(options.isPessimisticLocked(type)).execute(ctx.con)
            draftContext.resolveList(list)
        }
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun findRows(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        type: ImmutableType,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        block: BiConsumer<MutableQuery, Table<*>>
    ): List<ImmutableSpi> {
        return Internal.requiresNewDraftContext<List<ImmutableSpi>> { draftContext ->
            val list: List<ImmutableSpi> = Queries.createQuery(
                sqlClient,
                type,
                ExecutionPurpose.command(queryReason),
                FilterLevel.IGNORE_USER_FILTERS
            ) { q, table ->
                block.accept(q, table)
                q.select(
                    (table as Table<ImmutableSpi>).fetch(fetcher)
                )
            }.execute(con)
            draftContext.resolveList(list)
        }
    }

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun findRows(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        type: ImmutableType,
        queryReason: QueryReason,
        block: BiConsumer<MutableQuery, Table<*>>
    ): List<ImmutableSpi> {
        return Internal.requiresNewDraftContext<List<ImmutableSpi>> { draftContext ->
            val list: List<ImmutableSpi> = Queries.createQuery(
                sqlClient,
                type,
                ExecutionPurpose.command(queryReason),
                FilterLevel.IGNORE_USER_FILTERS
            ) { q, table ->
                block.accept(q, table)
                q.select(table as Table<ImmutableSpi>)
            }.execute(con)
            draftContext.resolveList(list)
        }
    }

    private fun findByKeys(
        ctx: SaveContext,
        queryReason: QueryReason,
        fetcher: Fetcher<ImmutableSpi>,
        keyProps: Collection<ImmutableProp>,
        keys: Set<Any?>
    ): List<ImmutableSpi> {
        val matchingProps = MutationKeys.matchingKeyProps(ctx.path.type, keyProps)
        return findRows(ctx, queryReason, fetcher) { q, t ->
            val keyExpr: Expression<Any?>
            if (matchingProps.size == 1) {
                val prop = matchingProps.iterator().next()
                keyExpr = if (prop.isReference(TargetLevel.PERSISTENT)) {
                    t.getAssociatedId<Any?>(prop)
                } else {
                    t.get<Any?>(prop)
                }
            } else {
                val arr: Array<Expression<*>> = Array(matchingProps.size) { i ->
                    val keyProp = matchingProps.elementAt(i)
                    if (keyProp.isReference(TargetLevel.PERSISTENT)) {
                        t.getAssociatedId<Any?>(keyProp)
                    } else {
                        t.get<Any?>(keyProp)
                    }
                }
                keyExpr = Tuples.expressionOf(arr)
            }
            q.where(keyExpr.nullableIn(keys))
        }
    }
}
