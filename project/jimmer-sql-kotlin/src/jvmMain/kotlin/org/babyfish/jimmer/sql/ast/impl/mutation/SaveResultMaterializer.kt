package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.EntitiesImpl
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetcherFactory
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.fetcher.impl.FetcherUtil
import org.babyfish.jimmer.sql.fetcher.impl.JoinFetchFieldVisitor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import java.util.Collections
import java.util.function.BiPredicate

class SaveResultMaterializer(private val ctx: SaveContext) {

    fun materialize(drafts: List<DraftSpi>, batches: Iterable<Batch<DraftSpi>>) {
        if (ctx.path.parent != null) {
            fetchIdIfNecessary(drafts, batches)
            return
        }
        val fetcher = ctx.fetcher
        if (fetcher == null) {
            fetchIdIfNecessary(drafts, batches)
            return
        }
        fetchImpl(drafts, batches, false)
    }

    private fun fetchIdIfNecessary(
        drafts: List<DraftSpi>,
        batches: Iterable<Batch<DraftSpi>>
    ) {
        if (ctx.options.mode != SaveMode.INSERT_IF_ABSENT) {
            return
        }
        if (!ctx.isIdRetrievingRequired()) {
            return
        }
        fetchImpl(drafts, batches, true)
    }

    @Suppress("UNCHECKED_CAST")
    private fun fetchImpl(
        drafts: List<DraftSpi>,
        batches: Iterable<Batch<DraftSpi>>,
        fillIdIfNecessary: Boolean
    ) {
        val arr = arrayOfNulls<DraftSpi>(drafts.size)
        var index = 0
        val unmatchedIds = ArrayList<Any?>()
        val nonIdObjects = ArrayList<DraftSpi>()
        var fetcher = ctx.fetcher
        val databaseDefaultArr = arrayOfNulls<DraftSpi>(drafts.size)
        val databaseDefaultIds = ArrayList<Any?>()
        val fetcherAnalysis = if (fetcher != null) SaveFetcherAnalysis.of(fetcher) else null
        val databaseDefaultProps: List<ImmutableProp> =
            if (fetcherAnalysis != null && fetcherAnalysis.isScalarOnly) {
                fetcherAnalysis.databaseDefaultProps
            } else {
                Collections.emptyList()
            }
        val canFetchDatabaseDefaults =
            fetcherAnalysis != null && databaseDefaultProps.isNotEmpty()
        val residualGroup: ResidualFetchGroup? =
            if (fetcher != null &&
                fetcherAnalysis != null &&
                !fillIdIfNecessary &&
                !isIdOnlyFetcher(fetcher)
            ) {
                ResidualFetchGroup(fetcher as Fetcher<Any>)
            } else {
                null
            }
        val idPropId = ctx.path.type.idProp.id
        val inputShapeMatcher = SaveShapeMatcher.forSaveInput(ctx.options)
        for (draft in drafts) {
            if (!fillIdIfNecessary && ctx.isSaveReturningNotAccepted(draft)) {
                // Returning row-count 0 rows must remain unmaterialized.
                ++index
                continue
            } else if (!draft.__isLoaded(idPropId)) {
                nonIdObjects.add(draft)
            } else if (fetcher != null && !matches(
                    draft,
                    fetcher,
                    true,
                    inputShapeMatcher
                )
            ) {
                val id = draft.__get(idPropId)
                if (canFetchDatabaseDefaults &&
                    fetcherAnalysis != null &&
                    fetcherAnalysis.isUnmatchedOnlyByDatabaseDefaultProps(draft)
                ) {
                    databaseDefaultArr[index] = draft
                    databaseDefaultIds.add(id)
                } else if (residualGroup != null && isRootVisibilityKnown(draft)) {
                    residualGroup.add(index, draft, id)
                } else {
                    arr[index] = draft
                    unmatchedIds.add(id)
                }
            }
            ++index
        }
        if (databaseDefaultIds.isNotEmpty()) {
            val sqlClient = ctx.options.sqlClient.caches { it.disableAll() }
            val databaseDefaultFetcher = databaseDefaultFetcher(databaseDefaultProps)
            val map: Map<Any?, ImmutableSpi> = (sqlClient.entities as EntitiesImpl)
                .forSaveCommandFetch(QueryReason.FETCHER)
                .forConnection(ctx.con)
                .findMapByIds(databaseDefaultFetcher, databaseDefaultIds)
            index = 0
            for (draft in databaseDefaultArr) {
                if (draft != null) {
                    val id = draft.__get(idPropId)
                    val fetched = map[id]
                    if (fetched != null) {
                        applyDatabaseDefaultProps(draft, fetched, databaseDefaultProps)
                    } else {
                        arr[index] = draft
                        unmatchedIds.add(id)
                    }
                }
                ++index
            }
        }
        if (residualGroup != null && residualGroup.ids.isNotEmpty()) {
            fetchResidual(
                residualGroup,
                arr,
                unmatchedIds,
                inputShapeMatcher,
                SaveShapeMatcher.forFetchedResult(ctx.options),
                fetcher!!,
                idPropId
            )
        }
        if (unmatchedIds.isNotEmpty()) {
            val sqlClient = ctx.options.sqlClient.caches { it.disableAll() }
            val map: Map<Any?, Any> = (sqlClient.entities as EntitiesImpl)
                .forSaveCommandFetch(
                    if (fillIdIfNecessary) {
                        QueryReason.GET_ID_FOR_PRE_SAVED_ENTITIES
                    } else {
                        QueryReason.FETCHER
                    }
                )
                .forConnection(ctx.con)
                .findMapByIds(
                    if (fillIdIfNecessary) {
                        FetcherImpl(ctx.path.type.javaClass as Class<Any>)
                    } else {
                        fetcher as Fetcher<Any>
                    },
                    unmatchedIds
                )
            index = 0
            val itr = drafts.listIterator() as MutableListIterator<DraftSpi>
            while (itr.hasNext()) {
                val draft = itr.next()
                if (arr[index] != null) {
                    val fetched = map[draft.__get(idPropId)]
                    val replacedDraft = replaceDraft(draft, fetched)
                    if (replacedDraft != null) {
                        itr.set(replacedDraft)
                    }
                }
                ++index
            }
        }
        if (nonIdObjects.isNotEmpty()) {
            if (drafts.size == 1) {
                val rowMap: Map<KeyMatcher.Group, List<ImmutableSpi>> = Rows.findByKeys(
                    ctx,
                    if (fillIdIfNecessary) {
                        QueryReason.GET_ID_FOR_PRE_SAVED_ENTITIES
                    } else {
                        QueryReason.FETCHER
                    },
                    if (fillIdIfNecessary) {
                        FetcherImpl(ctx.path.type.javaClass as Class<ImmutableSpi>)
                    } else {
                        fetcher as Fetcher<ImmutableSpi>
                    },
                    nonIdObjects,
                    null
                )
                if (rowMap.isNotEmpty()) {
                    val row = rowMap.values.iterator().next().iterator().next()
                    if (fillIdIfNecessary) {
                        drafts[0].__set(idPropId, row.__get(idPropId))
                    } else {
                        val itr = drafts.listIterator() as MutableListIterator<DraftSpi>
                        val draft = itr.next()
                        val replaceDraft = replaceDraft(draft, row)
                        if (replaceDraft != null) {
                            itr.set(replaceDraft)
                        }
                    }
                }
            } else {
                val keyMatcher = ctx.options.getKeyMatcher(ctx.path.type)
                for (batch in batches) {
                    val keyProps = batch.shape().keyProps(keyMatcher)
                    var unloadPropIds: MutableList<PropId>? = null
                    if (!fillIdIfNecessary) {
                        var actual = fetcher!!
                        unloadPropIds = ArrayList()
                        for (keyProp in keyProps) {
                            if (!(actual as FetcherImplementor<*>).__contains(keyProp.name)) {
                                actual = actual.add(keyProp.name)
                                unloadPropIds.add(keyProp.id)
                            }
                        }
                        fetcher = actual
                    }
                    var actualFetcher: Fetcher<ImmutableSpi>
                    if (fillIdIfNecessary) {
                        var f: Fetcher<ImmutableSpi> =
                            FetcherImpl(ctx.path.type.javaClass as Class<ImmutableSpi>)
                        for (keyProp in keyProps) {
                            f = f.add(keyProp.name)
                        }
                        actualFetcher = f
                    } else {
                        actualFetcher = fetcher as Fetcher<ImmutableSpi>
                    }
                    val map = Rows.findMapByKeys(
                        ctx,
                        if (fillIdIfNecessary) {
                            QueryReason.GET_ID_FOR_PRE_SAVED_ENTITIES
                        } else {
                            QueryReason.FETCHER
                        },
                        actualFetcher,
                        nonIdObjects
                    )
                    if (map.isEmpty()) {
                        continue
                    }
                    val unloadIds = unloadPropIds
                    val itr = drafts.listIterator() as MutableListIterator<DraftSpi>
                    while (itr.hasNext()) {
                        val draft = itr.next()
                        if (draft.__isLoaded(idPropId)) {
                            continue
                        }
                        val subMap = map.values.iterator().next()
                        val key = Keys.matchingKeyOf(draft, keyProps)
                        val fetched = subMap[key]
                        if (unloadIds == null) {
                            draft.__set(idPropId, fetched!!.__get(idPropId))
                        } else {
                            var newDraft = replaceDraft(draft, fetched)
                            if (newDraft != null) {
                                itr.set(newDraft)
                            } else {
                                newDraft = draft
                            }
                            for (unloadedPropId in unloadIds) {
                                newDraft.__unload(unloadedPropId)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun isRootVisibilityKnown(draft: DraftSpi): Boolean {
        val type = draft.__type()
        return ctx.hasSaveResultCoverage(draft) ||
            type.logicalDeletedInfo == null ||
            ctx.options.sqlClient.filters.getBehavior(type) == LogicalDeletedBehavior.IGNORED
    }

    private fun matches(
        draft: DraftSpi,
        fetcher: Fetcher<*>,
        trim: Boolean,
        inputShapeMatcher: SaveShapeMatcher
    ): Boolean {
        val uncoveredFetcher = uncoveredFetcher(draft, fetcher)
        if (!inputShapeMatcher.matches(draft, uncoveredFetcher, false)) {
            return false
        }
        if (trim) {
            inputShapeMatcher.trim(draft, fetcher)
        }
        return true
    }

    private fun fetchResidual(
        group: ResidualFetchGroup,
        arr: Array<DraftSpi?>,
        unmatchedIds: MutableList<Any?>,
        inputShapeMatcher: SaveShapeMatcher,
        shapeMatcher: SaveShapeMatcher,
        fetcher: Fetcher<*>,
        idPropId: PropId
    ) {
        val sqlClient = ctx.options.sqlClient.caches { it.disableAll() }
        val residualFetcher = residualFetcher(group, inputShapeMatcher) ?: return
        val fetchedList = fetchResidualEntities(sqlClient, residualFetcher, group)
        for (i in group.drafts.indices) {
            val draft = group.drafts[i]
            val id = draft.__get(idPropId)
            val fetched = fetchedList[i]
            if (mergeDraft(draft, fetched) &&
                shapeMatcher.matches(draft, fetcher, false)
            ) {
                shapeMatcher.trim(draft, fetcher)
            } else {
                arr[group.indexes[i]] = draft
                unmatchedIds.add(id)
            }
        }
    }

    private fun fetchResidualEntities(
        sqlClient: JSqlClientImplementor,
        fetcher: Fetcher<Any>,
        group: ResidualFetchGroup
    ): List<Any?> {
        val entities = ArrayList<Any?>(group.drafts.size)
        if (!JoinFetchFieldVisitor.hasTableFields(fetcher, sqlClient, true)) {
            for (i in group.drafts.indices) {
                entities.add(
                    ImmutableObjects.makeIdOnly<Any?>(
                        group.drafts[i].__type(),
                        group.ids[i]
                    )
                )
            }
            FetcherUtil.fetch<Any?>(sqlClient, ctx.con, fetcher, null, entities)
        } else {
            val map: Map<Any?, Any> = (sqlClient.entities as EntitiesImpl)
                .forSaveCommandFetch(QueryReason.FETCHER)
                .forConnection(ctx.con)
                .findMapByIds(fetcher, group.ids)
            for (id in group.ids) {
                entities.add(map[id])
            }
        }
        return entities
    }

    @Suppress("UNCHECKED_CAST")
    private fun uncoveredFetcher(draft: DraftSpi, fetcher: Fetcher<*>): Fetcher<*> {
        if (!ctx.hasSaveResultCoverage(draft)) {
            return fetcher
        }
        return FetcherFactory.filterByTypedProp(
            fetcher as Fetcher<Any>,
            null,
            FetcherFactory.PropFilter { _, prop, path ->
                path.isNotEmpty() ||
                    !SaveFetcherAnalysis.isScalarColumnProp(prop) ||
                    !ctx.isSaveResultCovered(draft, prop)
            }
        )
    }

    private fun residualFetcher(
        group: ResidualFetchGroup,
        inputShapeMatcher: SaveShapeMatcher
    ): Fetcher<Any>? {
        val rootType = group.fetcher.immutableType
        val typePredicate: BiPredicate<ImmutableType, List<ImmutableProp>>? =
            if (group.types.isNotEmpty()) {
                BiPredicate<ImmutableType, List<ImmutableProp>> { type, path ->
                    path.isNotEmpty() ||
                        type === rootType ||
                        containsAssignableType(group.types, type)
                }
            } else {
                null
            }
        val residualFetcher = FetcherFactory.filterByTypedProp(
            group.fetcher,
            typePredicate,
            FetcherFactory.PropFilter { type, prop, path ->
                path.isNotEmpty() ||
                    !SaveFetcherAnalysis.isScalarColumnProp(prop) ||
                    requiresScalarFetch(group, type, prop, inputShapeMatcher)
            }
        )
        return if (isIdOnlyFetcher(residualFetcher)) null else residualFetcher
    }

    private fun containsAssignableType(
        types: Collection<ImmutableType>,
        type: ImmutableType
    ): Boolean {
        for (actualType in types) {
            if (type.isAssignableFrom(actualType)) {
                return true
            }
        }
        return false
    }

    private fun requiresScalarFetch(
        group: ResidualFetchGroup,
        type: ImmutableType,
        prop: ImmutableProp,
        inputShapeMatcher: SaveShapeMatcher
    ): Boolean {
        for (draft in group.drafts) {
            if (type.isAssignableFrom(draft.__type()) &&
                !ctx.isSaveResultCovered(draft, prop) &&
                !inputShapeMatcher.isScalarPropSatisfiedByInput(draft, type, prop)
            ) {
                return true
            }
        }
        return false
    }

    private fun isIdOnlyFetcher(fetcher: Fetcher<*>): Boolean {
        if ((fetcher as FetcherImplementor<*>).__getTypeBranchFetcherMap().isNotEmpty()) {
            return false
        }
        val fieldMap: Map<String, Field> = fetcher.fieldMap
        return fieldMap.size == 1 && fieldMap.values.iterator().next().prop.isId
    }

    @Suppress("UNCHECKED_CAST")
    private fun databaseDefaultFetcher(props: List<ImmutableProp>): Fetcher<ImmutableSpi> {
        var fetcher: Fetcher<ImmutableSpi> =
            FetcherImpl(ctx.path.type.javaClass as Class<ImmutableSpi>)
        for (prop in props) {
            fetcher = fetcher.add(prop.name)
        }
        return fetcher
    }

    private fun applyDatabaseDefaultProps(
        draft: DraftSpi,
        fetched: ImmutableSpi,
        props: List<ImmutableProp>
    ) {
        for (prop in props) {
            val propId = prop.id
            if (fetched.__isLoaded(propId)) {
                draft.__set(propId, fetched.__get(propId))
                draft.__show(propId, fetched.__isVisible(propId))
            }
        }
    }

    private fun replaceDraft(draft: DraftSpi, fetched: Any?): DraftSpi? {
        if (fetched is DraftSpi) {
            return fetched
        }
        if (fetched is ImmutableSpi) {
            for (prop in draft.__type().props.values) {
                val propId = prop.id
                if (fetched.__isLoaded(propId)) {
                    if (!prop.isView) {
                        draft.__set(propId, fetched.__get(propId))
                    }
                    draft.__show(propId, fetched.__isVisible(propId))
                } else {
                    draft.__unload(propId)
                }
            }
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    private fun mergeDraft(draft: DraftSpi, fetched: Any?): Boolean {
        if (fetched is ImmutableSpi) {
            for (prop in draft.__type().props.values) {
                val propId = prop.id
                if (fetched.__isLoaded(propId)) {
                    if (!prop.isView) {
                        var value: Any? = fetched.__get(propId)
                        if (value != null) {
                            if (prop.isReferenceList(TargetLevel.OBJECT)) {
                                value = draft.__draftContext()!!.toDraftList<Any?, Any?>(
                                    draft,
                                    propId,
                                    value as List<Any?>,
                                    prop.elementClass as Class<Any?>,
                                    true
                                )
                            } else if (prop.isReference(TargetLevel.OBJECT)) {
                                value = draft.__draftContext()!!.toDraftObject<Any?>(value)
                            }
                        }
                        draft.__set(propId, value)
                    }
                    draft.__show(propId, fetched.__isVisible(propId))
                }
            }
            return true
        }
        return false
    }

    private class ResidualFetchGroup(val fetcher: Fetcher<Any>) {

        val indexes: MutableList<Int> = ArrayList()

        val drafts: MutableList<DraftSpi> = ArrayList()

        val ids: MutableList<Any?> = ArrayList()

        val types: MutableSet<ImmutableType> = LinkedHashSet()

        fun add(index: Int, draft: DraftSpi, id: Any?) {
            indexes.add(index)
            drafts.add(draft)
            ids.add(id)
            types.add(draft.__type())
        }
    }

    companion object {

        @JvmStatic
        fun keyLookupProps(ctx: SaveContext, batch: Batch<DraftSpi>): List<ImmutableProp> {
            val props = ArrayList<ImmutableProp>()
            val versionProp = batch.shape().type.versionProp
            if (versionProp != null) {
                props.add(versionProp)
            }
            val fetcher = ctx.fetcher
            if (ctx.path.parent == null && fetcher != null) {
                val matcher = SaveShapeMatcher.forSaveInput(ctx.options)
                for (prop in SaveFetcherAnalysis.of(fetcher, batch.shape().type).returningProps) {
                    if (props.contains(prop)) {
                        continue
                    }
                    for (draft in batch.entities()) {
                        if (ctx.options.isSaveResultReadsAllProperties ||
                            !matcher.isScalarPropSatisfiedByInput(
                                draft,
                                fetcher.immutableType,
                                prop
                            )
                        ) {
                            props.add(prop)
                            break
                        }
                    }
                }
            }
            return props
        }
    }
}
