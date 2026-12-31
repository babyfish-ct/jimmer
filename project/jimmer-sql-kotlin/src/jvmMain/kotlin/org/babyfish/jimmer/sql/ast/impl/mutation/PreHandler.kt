package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.*
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.util.ConcattedIterator
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.*
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.UserIdGenerator
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import java.util.*
import java.util.function.Predicate
import java.util.function.Supplier

interface PreHandler {

    fun add(draft: DraftSpi)

    fun insertedMap(): ShapedEntityMap<DraftSpi> = ShapedEntityMap.empty()

    fun updatedMap(): ShapedEntityMap<DraftSpi> = ShapedEntityMap.empty()

    fun mergedMap(): ShapedEntityMap<DraftSpi> = ShapedEntityMap.empty()

    fun originalIdObjMap(): Map<Any?, ImmutableSpi>? = null

    fun originalkeyObjMap(): Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>? = null

    fun batches(): Iterable<Batch<DraftSpi>> {
        return object : Iterable<Batch<DraftSpi>> {
            override fun iterator(): Iterator<Batch<DraftSpi>> {
                return ConcattedIterator.of(
                    insertedMap().iterator(),
                    updatedMap().iterator(),
                    mergedMap().iterator()
                )
            }
        }
    }

    fun associationBatches(): Iterable<Batch<DraftSpi>>

    companion object {

        @JvmStatic
        fun of(ctx: SaveContext): PreHandler {
            return when (ctx.options.mode) {
                SaveMode.INSERT_ONLY -> InsertPreHandler(ctx)
                SaveMode.INSERT_IF_ABSENT -> UpsertPreHandler(ctx, true)
                SaveMode.UPDATE_ONLY -> UpdatePreHandler(ctx)
                SaveMode.NON_IDEMPOTENT_UPSERT -> NonIdempotentUpsertHandler(ctx)
                else -> UpsertPreHandler(ctx, false)
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
abstract class AbstractPreHandler protected constructor(
    @JvmField val ctx: SaveContext
) : PreHandler {

    private val processor: DraftPreProcessor<DraftSpi>? =
        if (ctx.backReferenceOnly) null
        else ctx.options.sqlClient.getDraftPreProcessor(ctx.path.type) as DraftPreProcessor<DraftSpi>?

    private val interceptor: DraftInterceptor<Any, DraftSpi>? =
        if (ctx.backReferenceOnly) null
        else ctx.options.sqlClient.getDraftInterceptor(ctx.path.type) as DraftInterceptor<Any, DraftSpi>?

    private val idProp: ImmutableProp = ctx.path.type.idProp!!

    @JvmField
    val keyMatcher: KeyMatcher = ctx.options.getKeyMatcher(ctx.path.type)

    private val versionProp: ImmutableProp? = ctx.path.type.versionProp

    @JvmField
    val validatedIds: MutableSet<Any?>?

    @JvmField
    val draftsWithNothing: MutableList<DraftSpi>?

    @JvmField
    val draftsWithId: MutableList<DraftSpi> = ArrayList()

    @JvmField
    val draftsWithKey: MutableList<DraftSpi> = ArrayList()

    private var idObjMap: MutableMap<Any?, ImmutableSpi>? = null

    private var rootIdObjMap: Map<Any?, ImmutableSpi>? = null

    private var keyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>? = null

    private var generatedIdMap: MutableMap<KeyMatcher.Group, MutableMap<Any?, Any?>>? = null

    private var originalFetcher: Fetcher<ImmutableSpi>? = null

    private var associationMap: ShapedEntityMap<DraftSpi>? = null

    private var resolved = false

    init {
        val pathProp = ctx.path.prop
        validatedIds = if (pathProp != null && ctx.options.isAutoCheckingProp(pathProp)) {
            HashSet()
        } else {
            null
        }
        draftsWithNothing = if (isWildObjectAcceptable()) ArrayList() else null
    }

    override fun associationBatches(): Iterable<Batch<DraftSpi>> {
        var am = associationMap
        if (am == null) {
            val drafts = ArrayList<DraftSpi>()
            for (batch in batches()) {
                drafts.addAll(batch.entities())
            }
            am = createEntityMap(
                drafts,
                null,
                null,
                Predicate { prop -> prop.isId || (prop.isAssociation(TargetLevel.ENTITY) && !prop.isColumnDefinition) },
                SaveMode.UPSERT,
                null
            )
            associationMap = am
        }
        return am
    }

    override fun add(draft: DraftSpi) {
        validateLogicalDeletedValue(draft)
        val group = keyMatcher.match(draft)
        if (ctx.options.mode != SaveMode.INSERT_ONLY &&
            ctx.options.isKeyMatchingRequired(ctx.path.type) && group == null
        ) {
            throw IllegalArgumentException(
                "Cannot match entity type \"" + draft.__type() +
                    "\" by key: no complete key group is loaded. Required key groups: " + keyMatcher.toMap()
            )
        }
        val prop = ctx.path.prop
        if (prop != null && prop.isRemote) {
            for (draftProp in draft.__type().props.values) {
                if (!draftProp.isId && draft.__isLoaded(draftProp.id)) {
                    ctx.throwLongRemoteAssociation()
                }
            }
        }
        if (ctx.backReferenceOnly || ctx.isIdOnlyReference(draft)) {
            val vIds = validatedIds
            if (vIds != null) {
                vIds.add(draft.__get(draft.__type().idProp!!.id))
            }
            if (!ctx.backReferenceOnly) {
                return
            }
        }
        callPreProcessor(draft, group)
        if (ctx.options.mode != SaveMode.INSERT_ONLY &&
            ctx.options.isKeyBasedConflict(ctx.path.type) && group != null
        ) {
            draftsWithKey.add(draft)
        } else if (draft.__isLoaded(idProp.id)) {
            draftsWithId.add(draft)
        } else if (group == null) {
            val withNothing = draftsWithNothing
            if (withNothing == null) {
                ctx.throwNeitherIdNorKey(draft.__type(), emptySet())
                return
            }
            withNothing.add(draft)
        } else {
            draftsWithKey.add(draft)
        }
    }

    override fun originalIdObjMap(): Map<Any?, ImmutableSpi>? {
        return idObjMap
    }

    override fun originalkeyObjMap(): Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>? {
        return keyObjMap
    }

    fun findOldMapByIds(queryReason: QueryReason): MutableMap<Any?, ImmutableSpi> {
        val existing = idObjMap
        if (existing != null) {
            return existing
        }
        val map = Rows.findMapByIds(
            ctx,
            queryReason,
            originalFetcher(),
            draftsWithId
        )
        idObjMap = map
        return map
    }

    fun findOldMapByKeys(queryReason: QueryReason): Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>> {
        val existing = keyObjMap
        if (existing != null) {
            return existing
        }
        val keyMap = Rows.findMapByKeys(
            ctx,
            queryReason,
            originalFetcher(),
            draftsWithKey
        )
        keyObjMap = keyMap
        if (keyMap.isNotEmpty()) {
            val idMap = idObjMap ?: HashMap<Any?, ImmutableSpi>().also { idObjMap = it }
            val idPropId = ctx.path.type.idProp!!.id
            for (subMap in keyMap.values) {
                for (row in subMap.values) {
                    if (row.__isLoaded(idPropId)) {
                        idMap[row.__get(idPropId)] = row
                    }
                }
            }
        }
        return keyMap
    }

    fun isExistingDifferentTypeById(queryReason: QueryReason, draft: DraftSpi): Boolean {
        val type = ctx.path.type
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null ||
            inheritanceInfo.rootType === type
        ) {
            return false
        }
        val rootRow = findRootMapByIds(queryReason)[
            draft.__get(type.idProp!!.id)
        ]
        return rootRow != null && rootRow.__type() !== draft.__type()
    }

    @Suppress("UNCHECKED_CAST")
    private fun findRootMapByIds(queryReason: QueryReason): Map<Any?, ImmutableSpi> {
        val existing = rootIdObjMap
        if (existing != null) {
            return existing
        }
        val type = ctx.path.type
        val inheritanceInfo = type.inheritanceInfo!!
        val rootType = inheritanceInfo.rootType
        val fetcher: Fetcher<ImmutableSpi> =
            FetcherImpl<ImmutableSpi>(rootType.javaClass as Class<ImmutableSpi>)
                .add(inheritanceInfo.discriminatorProp.name)
        val draftIdPropId = type.idProp!!.id
        val rootIdPropId = rootType.idProp!!.id
        val ids = LinkedHashSet<Any?>((draftsWithId.size * 4 + 2) / 3)
        for (draft in draftsWithId) {
            if (draft.__isLoaded(draftIdPropId)) {
                ids.add(draft.__get(draftIdPropId))
            }
        }
        val rootMap: Map<Any?, ImmutableSpi>
        if (ids.isEmpty()) {
            rootMap = emptyMap()
        } else {
            val rows = Rows.findRows(
                ctx.options.sqlClient,
                ctx.con,
                rootType,
                queryReason,
                fetcher
            ) { q, t -> q.where(t.getId<Any?>().`in`(ids)) }
            val mutableMap = LinkedHashMap<Any?, ImmutableSpi>((rows.size * 4 + 2) / 3)
            for (row in rows) {
                mutableMap[row.__get(rootIdPropId)] = row
            }
            rootMap = mutableMap
        }
        rootIdObjMap = rootMap
        return rootMap
    }

    open fun isWildObjectAcceptable(): Boolean {
        return false
    }

    @Suppress("UNCHECKED_CAST")
    private fun originalFetcher(): Fetcher<ImmutableSpi> {
        val existing = originalFetcher
        if (existing != null) {
            return existing
        }
        val type = ctx.path.type
        var fetcher: Fetcher<ImmutableSpi> =
            FetcherImpl<ImmutableSpi>(type.javaClass as Class<ImmutableSpi>)
        for (keyProp in keyMatcher.allProps) {
            fetcher = fetcher.add(keyProp.name, IdOnlyFetchType.RAW)
        }
        val versionProp = type.versionProp
        if (versionProp != null && ctx.options.versionMode == VersionMode.ASSIGNMENT) {
            fetcher = fetcher.add(versionProp.name, IdOnlyFetchType.RAW)
        }
        val interceptor = ctx.options.sqlClient.getDraftInterceptor(type)
        if (interceptor != null) {
            val typedProps = interceptor.dependencies()
            if (typedProps != null) {
                for (typedProp in typedProps) {
                    fetcher = fetcher.add(typedProp.unwrap().name, IdOnlyFetchType.RAW)
                }
            }
        }
        if (ctx.backReferenceFrozen && !ctx.backReferenceProp!!.isMappedId) {
            fetcher = fetcher.add(ctx.backReferenceProp!!.name, IdOnlyFetchType.RAW)
        }
        originalFetcher = fetcher
        return fetcher
    }

    fun queryReason(hasId: Boolean, drafts: Collection<DraftSpi>): QueryReason {
        if (ctx.trigger != null && !isExplicitJoinedTypeChange(drafts)) {
            return QueryReason.TRIGGER
        }
        if (ctx.backReferenceFrozen && !ctx.backReferenceProp!!.isMappedId) {
            return QueryReason.TARGET_NOT_TRANSFERABLE
        }
        if (interceptor != null) {
            return QueryReason.INTERCEPTOR
        }
        val sqlClient = ctx.options.sqlClient
        val saveMode = ctx.options.mode
        val clearMode = saveMode == SaveMode.INSERT_ONLY || saveMode == SaveMode.UPDATE_ONLY
        val inheritanceInfo = ctx.path.type.inheritanceInfo
        val nativeKeyMatching = ctx.options.isKeyMatchingRequired(ctx.path.type) &&
            !clearMode && (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED)
        if (saveMode != SaveMode.INSERT_ONLY && ctx.options.isKeyBasedConflict(ctx.path.type) && !nativeKeyMatching) {
            val idPropId = ctx.path.type.idProp!!.id
            for (draft in drafts) {
                if (draft.__isLoaded(idPropId)) {
                    // The supplied id belongs to the insert arm; resolve the matched row by key.
                    return QueryReason.EXPLICIT_CONFLICT_TARGET
                }
            }
        }
        if (!clearMode &&
            ctx.options.isExactConflictTargetRequired(ctx.path.type) &&
            !sqlClient.dialect.isUpsertWithMultipleUniqueConstraintSupported() &&
            (saveMode == SaveMode.INSERT_IF_ABSENT || !isGuaranteedSingleConflictTarget(drafts))
        ) {
            return QueryReason.NO_MORE_UNIQUE_CONSTRAINTS_REQUIRED
        }
        if (ctx.updateWhereEnabled) {
            var optimisticLock = ctx.options.getOptimisticLockCondition(ctx.path.type) != null
            val versionProp = ctx.path.type.versionProp
            if (!optimisticLock && versionProp != null && ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK) {
                val versionPropId = versionProp.id
                for (draft in drafts) {
                    if (draft.__isLoaded(versionPropId)) {
                        optimisticLock = true
                        break
                    }
                }
            }
            if (optimisticLock) {
                return QueryReason.UPDATE_WHERE
            }
            if (saveMode != SaveMode.UPDATE_ONLY &&
                !clearMode &&
                !sqlClient.dialect.isUpsertWithUpdateWhereSupported()
            ) {
                return QueryReason.UPDATE_WHERE
            }
        }
        if (!clearMode &&
            saveMode != SaveMode.INSERT_IF_ABSENT &&
            hasSingleTableDiscriminatorGuard(drafts) &&
            !sqlClient.dialect.isUpsertWithUpdateWhereSupported()
        ) {
            return QueryReason.UPDATE_WHERE
        }
        if (!clearMode && !sqlClient.dialect.isUpsertSupported()) {
            return QueryReason.UPSERT_NOT_SUPPORTED
        }
        val allIdsLoaded = hasId || nativeKeyMatching && drafts.all {
            it.__isLoaded(ctx.path.type.idProp!!.id)
        }
        if (!allIdsLoaded) {
            val idGenerator = sqlClient.generatorContext.getIdGenerator(ctx.path.type)
            val clientGeneratedId = idGenerator is UserIdGenerator<*>
            if (!clearMode && clientGeneratedId && !sqlClient.dialect.isUpsertWithMultipleUniqueConstraintSupported()) {
                // A generated insert id must not become an alternative conflict target.
                return QueryReason.NO_MORE_UNIQUE_CONSTRAINTS_REQUIRED
            }
            if (!clearMode && !clientGeneratedId && !sqlClient.dialect.isNoIdUpsertSupported()) {
                return QueryReason.NO_ID_UPSERT_NOT_SUPPORTED
            }
            if (saveMode != SaveMode.UPDATE_ONLY) {
                if (idGenerator == null) {
                    ctx.throwNoIdGenerator()
                }
                val prop = ctx.path.prop
                if (prop != null && ctx.options.isKeyOnlyAsReference(prop) && isKeyOnly(drafts)) {
                    return QueryReason.KEY_ONLY_AS_REFERENCE
                }
                if (idGenerator !is IdentityIdGenerator && !clientGeneratedId) {
                    return QueryReason.IDENTITY_GENERATOR_REQUIRED
                }
            }
        }
        if (!clearMode) {
            if (saveMode != SaveMode.INSERT_IF_ABSENT &&
                !sqlClient.dialect.isUpsertWithOptimisticLockSupported()
            ) {
                val optimisticLockCondition = ctx.options.getOptimisticLockCondition(ctx.path.type)
                var useOptimisticLock = optimisticLockCondition != null
                if (!useOptimisticLock && ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK) {
                    val versionProp = ctx.path.type.versionProp
                    if (versionProp != null) {
                        val versionPropId = versionProp.id
                        for (draft in drafts) {
                            if (draft.__isLoaded(versionPropId)) {
                                useOptimisticLock = true
                                break
                            }
                        }
                    }
                }
                if (useOptimisticLock) {
                    if (optimisticLockCondition != null) {
                        return QueryReason.OPTIMISTIC_LOCK
                    }
                    if (this !is UpdatePreHandler) {
                        for (prop in ctx.path.type.props.values) {
                            if (prop.isId || !prop.isColumnDefinition) {
                                continue
                            }
                            val propId = prop.id
                            for (draft in drafts) {
                                if (draft.__isLoaded(propId)) {
                                    return QueryReason.OPTIMISTIC_LOCK
                                }
                            }
                        }
                    }
                    val versionPropId = ctx.path.type.versionProp!!.id
                    for (draft in drafts) {
                        if (draft.__isLoaded(versionPropId)) {
                            return QueryReason.OPTIMISTIC_LOCK
                        }
                    }
                }
            }
            if (!hasId) {
                val keyConstraintType = keyConstraintType()
                var constraint = ctx.path.type.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
                if (constraint == null && keyConstraintType !== ctx.path.type) {
                    constraint = keyConstraintType.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
                }
                if (constraint == null) {
                    return QueryReason.KEY_UNIQUE_CONSTRAINT_REQUIRED
                }
                if (!sqlClient.isUpsertWithUniqueConstraintSupported(keyConstraintType)) {
                    return QueryReason.NO_MORE_UNIQUE_CONSTRAINTS_REQUIRED
                }
                val logicalDeletedInfo = keyConstraintType.logicalDeletedInfo
                if (logicalDeletedInfo != null &&
                    logicalDeletedInfo.type == Boolean::class.javaPrimitiveType &&
                    !sqlClient.dialect.isUpsertWithConflictPredicateSupported()
                ) {
                    return QueryReason.LOGICAL_DELETED_CONFLICT_PREDICATE_UNSUPPORTED
                }
                if (!constraint.isNullNotDistinct ||
                    !sqlClient.dialect.isUpsertWithNullableKeySupported()
                ) {
                    for (keyProps in keyMatcher.toMap().values) {
                        val nullableGetters = ArrayList<PropertyGetter>()
                        for (getter in Shape.fullOf(sqlClient, ctx.path.type.javaClass).getters) {
                            if (getter.prop().isNullable && keyProps.contains(getter.prop())) {
                                nullableGetters.add(getter)
                            }
                        }
                        if (nullableGetters.isNotEmpty()) {
                            for (draft in drafts) {
                                for (nullableGetter in nullableGetters) {
                                    if (nullableGetter.get(draft) == null) {
                                        return QueryReason.NULL_NOT_DISTINCT_REQUIRED
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return QueryReason.NONE
    }

    private fun isGuaranteedSingleConflictTarget(drafts: Collection<DraftSpi>): Boolean {
        val type = ctx.path.type
        val idProp = type.idProp
        if (idProp != null) {
            val idPropId = idProp.id
            for (draft in drafts) {
                if (draft.__isLoaded(idPropId)) {
                    return false
                }
            }
        }
        var keyConstraintType = type
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null) {
            keyConstraintType = inheritanceInfo.rootType
        }
        var constraint = type.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
        if (constraint == null && keyConstraintType !== type) {
            constraint = keyConstraintType.javaClass.getAnnotation(KeyUniqueConstraint::class.java)
        }
        if (constraint == null || !constraint.noMoreUniqueConstraints) {
            return false
        }
        val modelGroups = keyConstraintType.keyMatcher.toMap()
        if (modelGroups.size != 1) {
            return false
        }
        val selectedProps = keyMatcher.toMap()[""]
        return selectedProps != null && sameProps(selectedProps, modelGroups.values.iterator().next())
    }

    private fun sameProps(a: Set<ImmutableProp>, b: Set<ImmutableProp>): Boolean {
        if (a.size != b.size) {
            return false
        }
        val originalProps = HashSet<ImmutableProp>()
        for (prop in a) {
            originalProps.add(prop.toOriginal())
        }
        for (prop in b) {
            if (!originalProps.remove(prop.toOriginal())) {
                return false
            }
        }
        return originalProps.isEmpty()
    }

    private fun hasSingleTableDiscriminatorGuard(drafts: Collection<DraftSpi>): Boolean {
        for (draft in drafts) {
            val type = draft.__type()
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo != null &&
                inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE &&
                !ctx.options.isTypeChangeAllowed(type) &&
                Operator.discriminatorGuardProp(ctx.options, inheritanceInfo, type) != null
            ) {
                return true
            }
        }
        return false
    }

    fun markPreselectedAccepted(draft: DraftSpi) {
        val type = draft.__type()
        if (ctx.options.getOptimisticLockCondition(type) != null) {
            return
        }
        val versionProp = type.versionProp
        if (versionProp != null &&
            ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK &&
            draft.__isLoaded(versionProp.id)
        ) {
            return
        }
        ctx.markPreselectedAccepted(draft)
    }

    private fun isExplicitJoinedTypeChange(drafts: Collection<DraftSpi>): Boolean {
        if (ctx.options.mode == SaveMode.INSERT_IF_ABSENT || drafts.isEmpty()) {
            return false
        }
        for (draft in drafts) {
            val type = draft.__type()
            if (!ctx.options.isTypeChangeAllowed(type)) {
                return false
            }
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo == null ||
                inheritanceInfo.strategy != InheritanceType.JOINED ||
                inheritanceInfo.rootType === type
            ) {
                return false
            }
        }
        return true
    }

    private fun keyConstraintType(): ImmutableType {
        val type = ctx.path.type
        val inheritanceInfo = type.inheritanceInfo
        return if (inheritanceInfo != null) inheritanceInfo.rootType else type
    }

    private fun callPreProcessor(draft: DraftSpi, group: KeyMatcher.Group?) {
        val processor = this.processor
        if (processor == null) {
            return
        }
        if (processor.ignoreIdOnly() &&
            ctx.options.isIdOnlyAsReference(ctx.path.prop) &&
            ImmutableObjects.isIdOnly(draft)
        ) {
            return
        }
        if (group != null &&
            ctx.options.isKeyOnlyAsReference(ctx.path.prop) &&
            processor.ignoreKeyOnly(group) &&
            isKeyOnly(draft, group.props)
        ) {
            return
        }
        processor.beforeSave(draft)
        validateLogicalDeletedValue(draft)
    }

    fun callInterceptor(items: MutableList<DraftInterceptor.Item<Any, DraftSpi>>) {
        if (items.isEmpty()) {
            return
        }
        for (item in items) {
            if (item.state.isIdOnly && ctx.options.isIdOnlyAsReference(ctx.path.prop)) {
                continue
            }
            if (item.state.isKeyOnly && ctx.options.isKeyOnlyAsReference(ctx.path.prop)) {
                continue
            }
            if (item.original == null && ctx.options.mode != SaveMode.UPDATE_ONLY) {
                val draft = item.draft
                assignId(draft, items.size > 1)
                assignVersion(draft)
                assignLocalDeletedInfo(draft)
                assignDefaultValues(draft)
            }
        }
        val interceptor = this.interceptor
        if (interceptor == null) {
            return
        }
        val idKeyColumnValueMap = LinkedHashMap<DraftPropKey, Any?>()
        val itr = items.iterator()
        while (itr.hasNext()) {
            val item = itr.next()
            val draft = item.draft
            val state = item.state
            if (state.isIdOnly &&
                interceptor.ignoreIdOnly() &&
                ctx.options.isIdOnlyAsReference(ctx.path.prop)
            ) {
                itr.remove()
                continue
            }
            val hasId = collectColumnValue(draft, idProp, idKeyColumnValueMap)
            val group = state.keyGroup
            if (state.isKeyOnly) {
                assert(group != null)
                if (interceptor.ignoreKeyOnly(group!!) && ctx.options.isKeyOnlyAsReference(ctx.path.prop)) {
                    itr.remove()
                    continue
                }
            }
            if (!hasId && group != null) {
                for (keyProp in group.props) {
                    collectColumnValue(draft, keyProp, idKeyColumnValueMap)
                }
            }
        }
        if (items.isEmpty()) {
            return
        }
        interceptor.beforeSaveAll(items)
        for (item in items) {
            validateLogicalDeletedValue(item.draft)
        }
        for (e in idKeyColumnValueMap.entries) {
            val key = e.key
            val prop = key.prop
            val value = columnValue(key.draft, prop)
            if (e.value != value) {
                ctx.throwIllegalInterceptorBehavior(prop)
            }
        }
    }

    fun assignId(draft: DraftSpi, deduplicate: Boolean) {
        val idPropId = idProp.id
        if (draft.__isLoaded(idPropId)) {
            return
        }
        val group = if (deduplicate) keyMatcher.match(draft) else null
        var ids = if (group != null) generatedIdMap?.get(group) else null
        var key: Any? = if (ids != null) Keys.matchingKeyOf(draft, group!!.props) else null
        var id: Any? = if (ids != null) ids[key] else null
        if (id == null) {
            id = ctx.allocateId()
            if (id != null && group != null) {
                // Resolve identity before generated ids become the batching/deduplication key.
                // Keep this registry local to the handler, whose save options and target type are shared.
                var map = generatedIdMap
                if (map == null) {
                    map = HashMap<KeyMatcher.Group, MutableMap<Any?, Any?>>()
                    generatedIdMap = map
                }
                var groupIds = ids
                if (groupIds == null) {
                    groupIds = HashMap<Any?, Any?>()
                    map[group] = groupIds
                    key = Keys.matchingKeyOf(draft, group.props)
                }
                groupIds[key] = id
            }
        }
        if (id != null) {
            draft.__set(idPropId, id)
        }
    }

    private fun assignVersion(draft: DraftSpi) {
        val versionProp = this.versionProp
        if (versionProp == null) {
            return
        }
        val versionPropId = versionProp.id
        if (!draft.__isLoaded(versionPropId)) {
            draft.__set(versionPropId, 0)
        }
    }

    private fun assignLocalDeletedInfo(draft: DraftSpi) {
        val logicalDeletedInfo = ctx.path.type.logicalDeletedInfo
        if (logicalDeletedInfo == null || draft.__isLoaded(logicalDeletedInfo.prop.id)) {
            return
        }
        val value = logicalDeletedInfo.allocateInitializedValue()
        draft.__set(logicalDeletedInfo.prop.id, value)
    }

    private fun validateLogicalDeletedValue(draft: DraftSpi) {
        val info = draft.__type().logicalDeletedInfo
        if (info != null && draft.__isLoaded(info.prop.id) && info.isDeleted(draft.__get(info.prop.id))) {
            throw IllegalArgumentException(
                "Cannot save a deleted value for property \"" + info.prop +
                    "\" at path \"" + ctx.path + "\"; use a delete command instead"
            )
        }
    }

    // Notes: This method can only be overridden by InsertPreHandler
    // Otherwise, it is bug!
    open fun assignDefaultValues(draft: DraftSpi) {
    }

    fun resolve() {
        if (!resolved) {
            try {
                validateAloneIds()
                onResolve()
                resolved = true
            } catch (ex: RuntimeException) {
                val translator: ExceptionTranslator<Exception>? = ctx.options.exceptionTranslator
                if (translator != null) {
                    val translatedException = translator.translate(ex, null)
                    if (translatedException is RuntimeException) {
                        throw translatedException
                    }
                    if (translatedException != null) {
                        throw ExecutionException("Cannot pre handle the saved data", ex)
                    }
                }
                throw ex
            }
        }
    }

    abstract fun onResolve()

    fun createEntityMap(
        i1: Iterable<DraftSpi>?,
        i2: Iterable<DraftSpi>?,
        i3: Iterable<DraftSpi>?,
        mode: SaveMode,
        originalMode: SaveMode?
    ): ShapedEntityMap<DraftSpi> {
        return createEntityMap(
            i1,
            i2,
            i3,
            Predicate { prop -> prop.isColumnDefinition },
            mode,
            originalMode
        )
    }

    fun createEntityMap(
        i1: Iterable<DraftSpi>?,
        i2: Iterable<DraftSpi>?,
        i3: Iterable<DraftSpi>?,
        propFilter: Predicate<ImmutableProp>,
        mode: SaveMode,
        originalMode: SaveMode?
    ): ShapedEntityMap<DraftSpi> {
        val entityMap = ShapedEntityMap<DraftSpi>(
            ctx.options.sqlClient,
            keyMatcher,
            propFilter,
            mode,
            originalMode,
            ctx.options.isKeyBasedConflict(ctx.path.type) &&
                mode != SaveMode.INSERT_ONLY && mode != SaveMode.UPDATE_ONLY
        )
        if (i1 != null) {
            for (draft in i1) {
                entityMap.add(draft)
            }
        }
        if (i2 != null) {
            for (draft in i2) {
                entityMap.add(draft)
            }
        }
        if (i3 != null) {
            for (draft in i3) {
                entityMap.add(draft)
            }
        }
        return entityMap
    }

    @Suppress("UNCHECKED_CAST")
    private fun validateAloneIds() {
        val ids = validatedIds
        if (ids == null || ids.isEmpty()) {
            return
        }
        val prop = ctx.path.prop!!
        if (prop.isRemote) {
            val targetIdPropId = prop.targetType!!.idProp!!.id
            val targets: List<ImmutableSpi> = try {
                ctx.options.sqlClient.microServiceExchange!!.findByIds(
                    prop.targetType!!.microServiceName,
                    ids,
                    FetcherImpl<ImmutableSpi>(prop.targetType!!.javaClass as Class<ImmutableSpi>)
                )
            } catch (ex: Exception) {
                ctx.throwFailedRemoteValidation()
                return
            }
            if (targets.size < ids.size) {
                for (target in targets) {
                    ids.remove(target.__get(targetIdPropId))
                }
                throw ctx.createIllegalTargetId(ids)
            }
        } else {
            val q = MutableRootQueryImpl<Table<Any>>(
                ctx.options.sqlClient,
                ctx.path.type,
                ExecutionPurpose.MUTATE,
                FilterLevel.IGNORE_ALL
            )
            val table = q.tableLikeImplementor as Table<*>
            q.where(table.getId<Any?>().`in`(ids))
            val actualTargetIds: List<Any?> = q.select<Any?>(table.getId<Any?>()).execute(ctx.con)
            if (actualTargetIds.size < ids.size) {
                actualTargetIds.forEach { ids.remove(it) }
                throw ctx.createIllegalTargetId(ids)
            }
        }
    }

    private fun isKeyOnly(drafts: Collection<DraftSpi>): Boolean {
        for (draft in drafts) {
            if (!isKeyOnly(draft, keyMatcher.matchedKeyProps(draft))) {
                return false
            }
        }
        return true
    }

    private fun isKeyOnly(draft: DraftSpi, keyProps: Set<ImmutableProp>): Boolean {
        var hasKey = false
        for (prop in ctx.path.type.props.values) {
            if (!prop.isColumnDefinition) {
                continue
            }
            var isLoaded = draft.__isLoaded(prop.id)
            if (isLoaded && prop.isReference(TargetLevel.PERSISTENT)) {
                val value = draft.__get(prop.id)
                if (value != null) {
                    val target = value as ImmutableSpi
                    if (!target.__isLoaded(target.__type().idProp!!.id)) {
                        isLoaded = false
                    }
                }
            }
            if (keyProps.contains(prop)) {
                if (isLoaded) {
                    hasKey = true
                } else {
                    return false
                }
            } else {
                if (isLoaded) {
                    return false
                }
            }
        }
        return hasKey
    }

    protected open fun newItem(draft: DraftSpi, original: ImmutableSpi?): DraftInterceptor.Item<Any, DraftSpi> {
        val idOnly = ImmutableObjects.isIdOnly(draft)
        val group = keyMatcher.match(draft)
        val keyOnly = group != null && isKeyOnly(draft, group.props)
        return DraftInterceptor.Item<Any, DraftSpi>(
            draft,
            original,
            DraftInterceptor.Item.State(group, idOnly, keyOnly)
        )
    }

    private class DraftPropKey(
        val draft: DraftSpi,
        val prop: ImmutableProp
    ) {

        override fun hashCode(): Int {
            var result = System.identityHashCode(draft)
            result = 31 * result + prop.hashCode()
            return result
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            val that = other as DraftPropKey
            if (draft !== that.draft) {
                return false
            }
            return prop == that.prop
        }
    }

    companion object {

        private val UNLOADED_COLUMN_VALUE = Any()

        private fun columnValue(draft: DraftSpi, prop: ImmutableProp): Any? {
            val propId = prop.id
            if (!draft.__isLoaded(propId)) {
                return UNLOADED_COLUMN_VALUE
            }
            val value = draft.__get(propId)
            if (value == null || !prop.isReference(TargetLevel.ENTITY)) {
                return value
            }
            val targetIdPropId = prop.targetType!!.idProp!!.id
            return (value as ImmutableSpi).__get(targetIdPropId)
        }

        private fun collectColumnValue(
            draft: DraftSpi,
            prop: ImmutableProp,
            valueMap: MutableMap<DraftPropKey, Any?>
        ): Boolean {
            val propId = prop.id
            if (!draft.__isLoaded(propId)) {
                return false
            }
            var value = draft.__get(propId)
            if (value != null && prop.isReference(TargetLevel.ENTITY)) {
                val targetIdPropId = prop.targetType!!.idProp!!.id
                value = (value as ImmutableSpi).__get(targetIdPropId)
            }
            valueMap[DraftPropKey(draft, prop)] = value
            return true
        }
    }
}

class InsertPreHandler(ctx: SaveContext) : AbstractPreHandler(ctx) {

    private var insertedMap: ShapedEntityMap<DraftSpi>? = null

    override fun insertedMap(): ShapedEntityMap<DraftSpi> {
        resolve()
        return insertedMap!!
    }

    override fun onResolve() {
        if (draftsWithKey.isNotEmpty()) {
            val idGenerator = ctx.options
                .sqlClient
                .generatorContext
                .getIdGenerator(ctx.path.type)
            if (idGenerator is UserIdGenerator<*>) {
                for (draft in draftsWithKey) {
                    assignId(draft, draftsWithKey.size > 1)
                }
            }
        }
        val withNothing = draftsWithNothing!!
        val items = ArrayList<DraftInterceptor.Item<Any, DraftSpi>>(
            withNothing.size +
                draftsWithId.size +
                draftsWithKey.size
        )
        for (draft in withNothing) {
            items.add(newItem(draft, null))
        }
        for (draft in draftsWithId) {
            items.add(newItem(draft, null))
        }
        for (draft in draftsWithKey) {
            items.add(newItem(draft, null))
        }
        callInterceptor(items)

        this.insertedMap = createEntityMap(
            withNothing,
            draftsWithId,
            draftsWithKey,
            SaveMode.INSERT_ONLY,
            null
        )
    }

    override fun isWildObjectAcceptable(): Boolean {
        return true
    }

    override fun assignDefaultValues(draft: DraftSpi) {
        for (prop in draft.__type().props.values) {
            val propId = prop.id
            if (draft.__isLoaded(propId)) {
                continue
            }
            val ref = ctx.options.sqlClient.getDefaultValueRef(prop)
            if (ref == null) {
                continue
            }
            val v = ref.value
            val evaluatedValue: Any? = if (v is Supplier<*>) v.get() else v
            draft.__set(propId, evaluatedValue)
        }
    }
}

class UpdatePreHandler(ctx: SaveContext) : AbstractPreHandler(ctx) {

    private var updatedMap: ShapedEntityMap<DraftSpi>? = null

    override fun updatedMap(): ShapedEntityMap<DraftSpi> {
        resolve()
        return updatedMap!!
    }

    override fun onResolve() {
        val items = ArrayList<DraftInterceptor.Item<Any, DraftSpi>>(
            draftsWithId.size + draftsWithKey.size
        )

        val idPropId = ctx.path.type.idProp!!.id

        if (draftsWithId.isNotEmpty()) {
            val queryReason = queryReason(true, draftsWithId)
            if (queryReason != QueryReason.NONE) {
                val idMap = findOldMapByIds(queryReason)
                val itr = draftsWithId.iterator()
                while (itr.hasNext()) {
                    val draft = itr.next()
                    val id = draft.__get(idPropId)
                    val original = idMap[id]
                    if (original != null) {
                        if (!ctx.updateWhereEnabled || SaveUpdateConditions.isAllowed(ctx, draft)) {
                            markPreselectedAccepted(draft)
                            items.add(newItem(draft, original))
                        } else {
                            itr.remove()
                        }
                    } else if (ctx.options.isTypeChangeAllowed(draft.__type()) &&
                        isExistingDifferentTypeById(queryReason, draft)
                    ) {
                        items.add(newItem(draft, null))
                    } else {
                        ctx.markRejected(draft)
                        ctx.markAssociationTargetUnavailable(draft)
                        itr.remove()
                    }
                }
            }
        }

        if (draftsWithKey.isNotEmpty()) {
            val queryReason = queryReason(false, draftsWithKey)
            if (queryReason != QueryReason.NONE) {
                val keyMap = findOldMapByKeys(queryReason)
                val itr = draftsWithKey.iterator()
                while (itr.hasNext()) {
                    val draft = itr.next()
                    val group = keyMatcher.match(draft)!!
                    val key = Keys.matchingKeyOf(draft, group.props)
                    val subMap = keyMap[group] ?: emptyMap()
                    val original = subMap[key]
                    if (original != null) {
                        val item = newItem(draft, original)
                        draft.__set(idPropId, original.__get(idPropId))
                        if (!ctx.updateWhereEnabled || SaveUpdateConditions.isAllowed(ctx, draft)) {
                            markPreselectedAccepted(draft)
                            items.add(item)
                        } else {
                            itr.remove()
                        }
                    } else {
                        ctx.markRejected(draft)
                        ctx.markAssociationTargetUnavailable(draft)
                        itr.remove()
                    }
                }
            }
        }
        callInterceptor(items)

        this.updatedMap = createEntityMap(
            null,
            draftsWithId,
            draftsWithKey,
            SaveMode.UPDATE_ONLY,
            null
        )
    }
}

open class UpsertPreHandler(
    ctx: SaveContext,
    private val ignoreUpdate: Boolean
) : AbstractPreHandler(ctx) {

    private var insertedMap: ShapedEntityMap<DraftSpi>? = null

    private var updatedMap: ShapedEntityMap<DraftSpi>? = null

    private var mergedMap: ShapedEntityMap<DraftSpi>? = null

    override fun insertedMap(): ShapedEntityMap<DraftSpi> {
        resolve()
        return insertedMap!!
    }

    override fun updatedMap(): ShapedEntityMap<DraftSpi> {
        resolve()
        return updatedMap!!
    }

    override fun mergedMap(): ShapedEntityMap<DraftSpi> {
        resolve()
        return mergedMap!!
    }

    override fun onResolve() {
        val idPropId = ctx.path.type.idProp!!.id
        var insertedList: MutableList<DraftSpi>? = null
        var updatedList: MutableList<DraftSpi>? = null
        var updatedWithoutKeyList: MutableList<DraftSpi>? = null

        val items = ArrayList<DraftInterceptor.Item<Any, DraftSpi>>(
            (draftsWithNothing?.size ?: 0) +
                draftsWithId.size +
                draftsWithKey.size
        )

        val withNothing = draftsWithNothing
        if (withNothing != null && withNothing.isNotEmpty()) {
            for (draft in withNothing) {
                items.add(newItem(draft, null))
            }
        }

        if (draftsWithId.isNotEmpty()) {
            val queryReason = queryReason(true, draftsWithId)
            if (queryReason != QueryReason.NONE) {
                val inserted = ArrayList<DraftSpi>()
                insertedList = inserted
                val updated = ArrayList<DraftSpi>()
                updatedList = updated
                val idMap = findOldMapByIds(queryReason)
                val itr = draftsWithId.iterator()
                while (itr.hasNext()) {
                    val draft = itr.next()
                    val original = idMap[draft.__get(idPropId)]
                    if (original == null) {
                        val existingDifferentType = isExistingDifferentTypeById(queryReason, draft)
                        itr.remove()
                        if (ctx.options.isTypeChangeAllowed(draft.__type()) && existingDifferentType && !ignoreUpdate) {
                            updated.add(draft)
                            items.add(newItem(draft, null))
                        } else if (!existingDifferentType) {
                            inserted.add(draft)
                            items.add(newItem(draft, null))
                        }
                    } else if (!ignoreUpdate) {
                        if (!ctx.updateWhereEnabled || SaveUpdateConditions.isAllowed(ctx, draft)) {
                            markPreselectedAccepted(draft)
                            updated.add(draft)
                            items.add(newItem(draft, original))
                        }
                    }
                }
            } else {
                updatedList = ArrayList(draftsWithId)
            }
        }

        if (draftsWithKey.isNotEmpty()) {
            val queryReason = queryReason(false, draftsWithKey)
            if (queryReason != QueryReason.NONE) {
                val inserted = insertedList ?: ArrayList<DraftSpi>().also { insertedList = it }
                val updatedWithoutKey = ArrayList<DraftSpi>()
                updatedWithoutKeyList = updatedWithoutKey
                val keyMap = findOldMapByKeys(queryReason)
                val itr = draftsWithKey.iterator()
                while (itr.hasNext()) {
                    val draft = itr.next()
                    val group = ctx.options.getKeyMatcher(ctx.path.type).match(draft)!!
                    val key = Keys.matchingKeyOf(draft, group.props)
                    val subMap = keyMap[group] ?: emptyMap()
                    val original = subMap[key]
                    if (original == null) {
                        inserted.add(draft)
                        itr.remove()
                        items.add(newItem(draft, null))
                    } else {
                        val item = if (!ignoreUpdate) newItem(draft, original) else null
                        if (!ignoreUpdate || ctx.isIdRetrievingRequired()) {
                            draft.__set(idPropId, original.__get(idPropId))
                        }
                        if (!ignoreUpdate) {
                            if (!ctx.updateWhereEnabled || SaveUpdateConditions.isAllowed(ctx, draft)) {
                                markPreselectedAccepted(draft)
                                updatedWithoutKey.add(draft)
                                items.add(item!!)
                            }
                        }
                    }
                }
            }
        }
        callInterceptor(items)

        this.insertedMap = createEntityMap(
            null,
            insertedList,
            draftsWithNothing,
            SaveMode.INSERT_ONLY,
            SaveMode.UPSERT
        )
        if (insertedList == null) {
            this.updatedMap = ShapedEntityMap.empty()
            this.mergedMap = createEntityMap(
                null,
                draftsWithId,
                draftsWithKey,
                if (ignoreUpdate) SaveMode.INSERT_IF_ABSENT else SaveMode.UPSERT,
                SaveMode.UPSERT
            )
        } else if (ignoreUpdate) {
            this.updatedMap = ShapedEntityMap.empty()
            this.mergedMap = ShapedEntityMap.empty()
        } else {
            this.updatedMap = createEntityMap(null, updatedList, null, SaveMode.UPDATE_ONLY, SaveMode.UPSERT)
            updatedWithoutKeyList?.let { list ->
                if (list.isNotEmpty()) {
                    val updated = this.updatedMap!!
                    for (draft in list) {
                        updated.add(draft, true)
                    }
                }
            }
            // key如果在数据库存在的情况下 updatedMap不为空 如果不做判断会导致多一条merge sql
            if (this.updatedMap != null) {
                this.mergedMap = ShapedEntityMap.empty()
            } else {
                this.mergedMap = createEntityMap(
                    null,
                    draftsWithId,
                    draftsWithKey,
                    SaveMode.UPSERT,
                    SaveMode.UPSERT
                )
            }
        }
    }
}

class NonIdempotentUpsertHandler(ctx: SaveContext) : UpsertPreHandler(ctx, false) {

    override fun isWildObjectAcceptable(): Boolean {
        return true
    }
}
