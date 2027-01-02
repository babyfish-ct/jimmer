package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.spi.ImmutableTypeImplementor
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.*
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.table.spi.UntypedJoinDisabledTableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.meta.*
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.*
import java.sql.*
import java.util.function.Supplier

class Operator internal constructor(
    @JvmField val ctx: SaveContext,
    private val ownerAcceptanceRequired: Boolean
) {

    constructor(ctx: SaveContext) : this(ctx, false)

    companion object {

        private const val GENERAL_OPTIMISTIC_DISABLED_JOIN_REASON =
            "Joining is disabled in general optimistic lock"

        private val SIMPLE_ILLEGAL_ROW_COUNTS = intArrayOf(-1)

        private val EMPTY_ROW_COUNTS = IntArray(0)

        private fun rowCount(rowCounts: IntArray): Int {
            var sumRowCount = 0
            for (rowCount in rowCounts) {
                if (rowCount != 0) {
                    sumRowCount++
                }
            }
            return sumRowCount
        }

        @JvmStatic
        fun renderAssignmentValue(
            builder: AbstractSqlBuilder<*>,
            assignment: SaveAssignment,
            targetPrefix: String,
            targetSuffix: String,
            inputPrefix: String?,
            inputSuffix: String
        ) {
            if (assignment.value == null) {
                if (inputPrefix == null) {
                    (builder as BatchSqlBuilder).variable(assignment.target)
                } else {
                    builder.sql(inputPrefix).sql(assignment.target).sql(inputSuffix)
                }
                return
            }
            builder.pushValueGetterRender(targetPrefix, targetSuffix)
            builder.pushSaveInputValueRender(inputPrefix, inputSuffix)
            try {
                builder.ast(assignment.value as Ast, Int.MAX_VALUE)
            } finally {
                builder.popSaveInputValueRender()
                builder.popValueGetterRender()
            }
        }

        @JvmStatic
        fun joinedRootShape(
            sqlClient: JSqlClientImplementor,
            rootType: ImmutableType,
            sample: DraftSpi
        ): Shape {
            val inheritanceInfo = rootType.inheritanceInfo
            return Shape.of(
                sqlClient,
                rootType,
                sample,
                java.util.function.Predicate { prop ->
                    inheritanceInfo == null || inheritanceInfo.isPropAvailableInTable(prop, rootType)
                }
            )
        }

        @JvmStatic
        fun joinedStageShape(
            sqlClient: JSqlClientImplementor,
            parentTableType: ImmutableType,
            tableType: ImmutableType,
            sample: DraftSpi
        ): Shape {
            val inheritanceInfo = tableType.inheritanceInfo
            return Shape.of(
                sqlClient,
                tableType,
                sample,
                java.util.function.Predicate { prop ->
                    prop.isId ||
                        (prop.isColumnDefinition &&
                            (inheritanceInfo == null ||
                                (inheritanceInfo.isPropAvailableInTable(prop, tableType) &&
                                    !inheritanceInfo.isPropAvailableInTable(prop, parentTableType))))
                }
            )
        }

        @JvmStatic
        fun discriminatorGuardProp(
            options: SaveOptions,
            inheritanceInfo: InheritanceInfo?,
            type: ImmutableType
        ): ImmutableProp? {
            if (inheritanceInfo == null) {
                return null
            }
            val resolvedMode: TypeMatchMode = TypeMatchModes.resolve(type, options.getTypeMatchMode(type))
            if (resolvedMode == TypeMatchMode.POLYMORPHIC) {
                if (inheritanceInfo.rootType === type) {
                    return null
                }
                val concreteTypes = inheritanceInfo.getConcreteTypes(type)
                if (concreteTypes.size == 1 && concreteTypes.iterator().next() === type) {
                    return inheritanceInfo.discriminatorProp
                }
                throw ExecutionException(
                    "Cannot save inheritance entity type \"" +
                        type +
                        "\" with " +
                        TypeMatchMode.POLYMORPHIC +
                        " type match mode because polymorphic non-root save/update is not supported yet"
                )
            }
            if (!type.isInstantiable) {
                throw ExecutionException(
                    "Cannot save inheritance entity type \"" +
                        type +
                        "\" exactly because it is abstract"
                )
            }
            return inheritanceInfo.discriminatorProp
        }

        private fun implicitKeyProps(discriminatorGuardProp: ImmutableProp?): Collection<ImmutableProp> {
            if (discriminatorGuardProp != null) {
                return java.util.Collections.singleton(discriminatorGuardProp)
            }
            return java.util.Collections.emptySet()
        }

        @JvmStatic
        fun fakeUpdateGetter(sqlClient: JSqlClientImplementor, tableType: ImmutableType): PropertyGetter {
            return PropertyGetter
                .propertyGetters(sqlClient, (tableType as ImmutableTypeImplementor).fakeUpdateProp!!)[0]
        }

        @JvmStatic
        fun joinedTableTypes(rootType: ImmutableType, type: ImmutableType): List<ImmutableType> {
            val tableTypes = ArrayList<ImmutableType>()
            var t: ImmutableType? = type
            while (t != null && t !== rootType) {
                if (t.isEntity) {
                    tableTypes.add(t)
                }
                t = t.primarySuperType
            }
            java.util.Collections.reverse(tableTypes)
            return tableTypes
        }

        private fun batchOfChangedRows(base: Batch<DraftSpi>, rowCounts: IntArray): Batch<DraftSpi> {
            if (rowCounts.size == 0) {
                return batchOf(base, base.shape(), EntityList())
            }
            val entities = EntityList<DraftSpi>()
            var index = 0
            for (item in base.entities().items()) {
                if (index < rowCounts.size && rowCounts[index++] != 0) {
                    entities.add(item.getEntity())
                }
            }
            return batchOf(base, base.shape(), entities)
        }

        private fun acceptedOriginalEntities(base: Batch<DraftSpi>, rowCounts: IntArray): EntityList<DraftSpi> {
            val entities = EntityList<DraftSpi>()
            if (rowCounts.size == 0) {
                return entities
            }
            var index = 0
            for (item in base.entities().items()) {
                if (index < rowCounts.size && rowCounts[index++] != 0) {
                    for (draft in item.getOriginalEntities()) {
                        entities.add(draft)
                    }
                }
            }
            return entities
        }

        private fun batchOfRows(base: Batch<DraftSpi>, ids: Set<Any?>): Batch<DraftSpi> {
            if (ids.isEmpty()) {
                return batchOf(base, base.shape(), EntityList())
            }
            val entities = EntityList<DraftSpi>()
            val idPropId = base.shape().type.idProp!!.id
            for (item in base.entities().items()) {
                if (ids.contains(item.getEntity().__get(idPropId))) {
                    entities.add(item.getEntity())
                }
            }
            return batchOf(base, base.shape(), entities)
        }

        private fun batchOfRowsNotIn(base: Batch<DraftSpi>, ids: Set<Any?>): Batch<DraftSpi> {
            val entities = EntityList<DraftSpi>()
            val idPropId = base.shape().type.idProp!!.id
            for (item in base.entities().items()) {
                val id = item.getEntity().__get(idPropId)
                if (id == null || !ids.contains(id)) {
                    entities.add(item.getEntity())
                }
            }
            return batchOf(base, base.shape(), entities)
        }

        private fun acceptedOriginalEntities(base: Batch<DraftSpi>, ids: Set<Any?>): EntityList<DraftSpi> {
            val entities = EntityList<DraftSpi>()
            if (ids.isEmpty()) {
                return entities
            }
            val idPropId = base.shape().type.idProp!!.id
            for (item in base.entities().items()) {
                if (ids.contains(item.getEntity().__get(idPropId))) {
                    for (draft in item.getOriginalEntities()) {
                        entities.add(draft)
                    }
                }
            }
            return entities
        }

        private fun batchOf(base: Batch<DraftSpi>, shape: Shape): Batch<DraftSpi> {
            return batchOf(base, shape, base.entities())
        }

        private fun batchOf(
            base: Batch<DraftSpi>,
            shape: Shape,
            entities: EntityCollection<DraftSpi>
        ): Batch<DraftSpi> {
            return object : Batch<DraftSpi> {

                override fun shape(): Shape {
                    return shape
                }

                override fun entities(): EntityCollection<DraftSpi> {
                    return entities
                }

                override fun mode(): SaveMode {
                    return base.mode()
                }

                override fun originalMode(): SaveMode {
                    return base.originalMode()
                }
            }
        }

        private fun compareJoinedCleanupTableTypes(
            strategy: MetadataStrategy,
            a: ImmutableType,
            b: ImmutableType
        ): Int {
            var cmp = Integer.compare(b.allTypes.size, a.allTypes.size)
            if (cmp != 0) {
                return cmp
            }
            cmp = a.getTableName(strategy).compareTo(b.getTableName(strategy))
            if (cmp != 0) {
                return cmp
            }
            return a.javaClass.name.compareTo(b.javaClass.name)
        }
    }

    private fun discriminatorProp(inheritanceInfo: InheritanceInfo?): ImmutableProp? {
        if (inheritanceInfo == null) {
            return null
        }
        return inheritanceInfo.discriminatorProp
    }

    public fun insert(batch: Batch<DraftSpi>): MutationRows {
        if (batch.entities().isEmpty()) {
            return MutationRows.EMPTY
        }
        val type = batch.shape().type
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
        ) {
            return insertJoined(batch, inheritanceInfo)
        }
        insert(batch, ctx.path.type, discriminatorProp(inheritanceInfo))
        return MutationRows.accepted(batch.entities())
    }

    private fun insertJoined(batch: Batch<DraftSpi>, inheritanceInfo: InheritanceInfo): MutationRows {
        val sqlClient = ctx.options.sqlClient
        var sample = batch.entities().iterator().next()
        val rootType = inheritanceInfo.rootType
        var rootShape = joinedRootShape(sqlClient, rootType, sample)
        insertJoinedRoot(batchOf(batch, rootShape), inheritanceInfo)
        var previousTableType = rootType
        for (tableType in joinedTableTypes(rootType, batch.shape().type)) {
            val shape = joinedStageShape(sqlClient, previousTableType, tableType, sample)
            insertJoinedStage(batchOf(batch, shape), tableType)
            previousTableType = tableType
        }
        return MutationRows.accepted(batch.entities())
    }

    fun insertJoinedRoot(batch: Batch<DraftSpi>, inheritanceInfo: InheritanceInfo) {
        insert(batch, inheritanceInfo.rootType, discriminatorProp(inheritanceInfo))
    }

    fun insertJoinedStage(batch: Batch<DraftSpi>, tableType: ImmutableType) {
        insert(batch, tableType, null)
    }

    fun updateJoinedRootStage(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo,
        forceAllRows: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        return update(
            originalIdObjMap,
            originalKeyObjMap,
            batch,
            inheritanceInfo.rootType,
            null,
            discriminatorProp(inheritanceInfo),
            java.util.Collections.emptyList(),
            forceAllRows,
            forceOneByOne
        )
    }

    fun updateJoinedStage(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo
    ) {
        updateJoinedChildWithRootGuard(batch, tableType, rootType, inheritanceInfo)
    }

    fun upsertJoinedRootStage(
        batch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo,
        ignoreUpdate: Boolean,
        forceMatchedUpdate: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        return upsert(
            batch,
            inheritanceInfo.rootType,
            discriminatorProp(inheritanceInfo),
            false,
            discriminatorProp(inheritanceInfo),
            java.util.Collections.emptyList(),
            ignoreUpdate,
            forceMatchedUpdate,
            forceOneByOne
        )
    }

    fun upsertJoinedStage(batch: Batch<DraftSpi>, tableType: ImmutableType) {
        upsert(batch, tableType, null, false, null, java.util.Collections.emptyList(), false, false)
    }

    private fun insert(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?
    ) {
        insert(batch, tableType, discriminatorProp, true)
    }

    private fun insert(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        fireTrigger: Boolean
    ) {
        if (batch.entities().isEmpty()) {
            return
        }
        // Reference-only objects have already been excluded by PreHandler.
        // An insert can have only an ID column even when the object has backward associations.
        validate(batch.shape(), true, implicitKeyProps(null))

        val sqlClient = ctx.options.sqlClient
        val discriminatorGetter = if (discriminatorProp != null) {
            PropertyGetter.propertyGetters(sqlClient, discriminatorProp)[0]
        } else {
            null
        }
        val inheritanceInfo = tableType.inheritanceInfo
        val defaultGetters = ArrayList<PropertyGetter>()
        for (getter in Shape.fullOf(sqlClient, tableType.javaClass).getters) {
            if ((inheritanceInfo == null || inheritanceInfo.isPropAvailableInTable(getter.prop(), tableType)) &&
                getter.metadata().hasDefaultValue &&
                !batch.shape().contains(getter)
            ) {
                defaultGetters.add(getter)
            }
        }
        var identityIdGenerator: IdentityIdGenerator? = null
        var sequenceIdGenerator: SequenceIdGenerator? = null
        var userIdGenerator: UserIdGenerator<*>? = null
        if (batch.shape().idGetters.isEmpty()) {
            val idGenerator = sqlClient.generatorContext.getIdGenerator(tableType)
            if (idGenerator is SequenceIdGenerator) {
                sequenceIdGenerator = idGenerator
            } else if (idGenerator is UserIdGenerator<*>) {
                userIdGenerator = idGenerator
            } else if (idGenerator is IdentityIdGenerator) {
                identityIdGenerator = idGenerator
            } else {
                ctx.throwIllegalIdGenerator(
                    "In order to insert object without id, the id generator must be identity or sequence"
                )
            }
        }

        if (userIdGenerator != null) {
            val javaType = tableType.javaClass
            val idPropId = tableType.idProp!!.id
            for (draft in batch.entities()) {
                val id = userIdGenerator.generate(javaType)
                if (id == null || id.javaClass != tableType.idProp!!.returnClass) {
                    ctx.throwIllegalGeneratedId(id)
                }
                draft.__set(idPropId, id)
            }
        }

        val upsertMask: UpsertMask<*>?
        val conflictProps: List<ImmutableProp>
        if (batch.originalMode() == SaveMode.UPSERT) {
            upsertMask = ctx.options.getUpsertMask(tableType)
            if (batch.shape().idGetters.isNotEmpty()) {
                conflictProps = java.util.Collections.singletonList(batch.shape().type.idProp!!)
            } else {
                val keyProps = batch.shape().keyProps(
                    ctx.options.getKeyMatcher(tableType),
                    implicitKeyProps(null)
                )
                conflictProps = MutationKeys.keyAndLogicalDeletedProps(batch.shape().type, keyProps)
            }
        } else {
            upsertMask = null
            conflictProps = java.util.Collections.emptyList()
        }

        val insertedGetters = ArrayList<PropertyGetter>()
        for (getter in batch.shape().getters) {
            if (getter.prop().isColumnDefinition &&
                getter.isInsertable(conflictProps, upsertMask)
            ) {
                insertedGetters.add(getter)
            }
        }

        val returning =
            if (userIdGenerator == null) {
                SaveReturning.forInsert(
                    ctx,
                    batch.shape(),
                    batch.entities(),
                    tableType,
                    sequenceIdGenerator,
                    identityIdGenerator != null || sequenceIdGenerator != null,
                    insertedGetters,
                    discriminatorGetter,
                    defaultGetters
                )
            } else {
                null
            }
        if (returning != null) {
            val rowCount = rowCount(returning.executeInsert(batch.entities()))
            completeInsertedFetcherFields(batch)
            val trigger = if (fireTrigger) ctx.trigger else null
            if (trigger != null) {
                for (draft in batch.entities()) {
                    trigger.modifyEntityTable(null, draft)
                }
            }
            AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount)
            return
        }

        val strategy = sqlClient.metadataStrategy
        val builder = BatchSqlBuilder(
            sqlClient,
            batch.entities().size < 2 || ctx.options.isBatchForbidden
        )
        builder.sql("insert into ")
            .sql(tableType.getTableName(strategy))
            .enter(AbstractSqlBuilder.ScopeType.TUPLE)
        if (sequenceIdGenerator != null) {
            builder.separator().sql(tableType.idProp!!.getStorage<SingleColumn>(strategy)!!.name)
        }
        for (getter in insertedGetters) {
            if (getter.prop().isId && getter.isInsertable(conflictProps, upsertMask)) {
                builder.separator().sql(getter)
            }
        }
        if (discriminatorGetter != null) {
            builder.separator().sql(discriminatorGetter)
        }
        for (getter in insertedGetters) {
            if (!getter.prop().isId &&
                getter.prop().isColumnDefinition &&
                getter.isInsertable(conflictProps, upsertMask)
            ) {
                builder.separator().sql(getter)
            }
        }
        for (defaultGetter in defaultGetters) {
            if (defaultGetter.isInsertable(conflictProps, upsertMask)) {
                builder.separator().sql(defaultGetter)
            }
        }
        builder.leave().sql(" values").enter(AbstractSqlBuilder.ScopeType.TUPLE)
        if (sequenceIdGenerator != null) {
            builder.separator()
                .sql("(")
                .sql(
                    sqlClient.dialect.getSelectIdFromSequenceSql(sequenceIdGenerator.sequenceName)
                )
                .sql(")")
        } else if (userIdGenerator != null) {
            val fullShape = Shape.fullOf(sqlClient, tableType.javaClass)
            builder.separator()
            for (getter in fullShape.idGetters) {
                builder.separator().sql(getter)
            }
        }
        for (getter in insertedGetters) {
            if (getter.prop().isId && getter.isInsertable(conflictProps, upsertMask)) {
                builder.separator().variable(getter)
            }
        }
        if (discriminatorGetter != null) {
            builder.separator().variable(discriminatorGetter)
        }
        for (getter in insertedGetters) {
            if (!getter.prop().isId &&
                getter.prop().isColumnDefinition &&
                getter.isInsertable(conflictProps, upsertMask)
            ) {
                builder.separator().variable(getter)
            }
        }
        for (defaultGetter in defaultGetters) {
            if (defaultGetter.isInsertable(conflictProps, upsertMask)) {
                builder.separator().defaultVariable(defaultGetter)
            }
        }
        builder.leave()
        if ((identityIdGenerator != null || sequenceIdGenerator != null) &&
            sqlClient.dialect.isInsertedIdReturningRequired()
        ) {
            builder.sql(" returning ")
                .sql(
                    tableType.idProp!!
                        .getStorage<SingleColumn>(sqlClient.metadataStrategy)!!
                        .name
                )
        }

        val rowCount = execute(builder, batch, false, false)
        completeInsertedFetcherFields(batch)
        // Fire the trigger after `execute` so the draft already reflects its final,
        // post-execution state (generated id, version, ...) before being captured.
        val trigger = if (fireTrigger) ctx.trigger else null
        if (trigger != null) {
            for (draft in batch.entities()) {
                trigger.modifyEntityTable(null, draft)
            }
        }
        AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount)
    }

    private fun completeInsertedFetcherFields(batch: Batch<DraftSpi>) {
        val fetcher = ctx.fetcher
        if (fetcher == null || ctx.path.parent != null) {
            return
        }
        val analysis = SaveFetcherAnalysis.of(fetcher, batch.shape().type)
        if (analysis.hasTypeBranches()) {
            return
        }
        val props = analysis.completableProps
        if (props.isEmpty()) {
            return
        }
        for (item in batch.entities().items()) {
            completeInsertedFetcherFields(item.getEntity(), props)
            for (draft in item.getOriginalEntities()) {
                if (draft !== item.getEntity()) {
                    completeInsertedFetcherFields(draft, props)
                }
            }
        }
    }

    private fun completeInsertedFetcherFields(draft: DraftSpi, props: List<ImmutableProp>) {
        for (prop in props) {
            val propId = prop.id
            if (draft.__isLoaded(propId)) {
                continue
            }
            val defaultRef = ctx.options.sqlClient.getDefaultValueRef(prop)
            if (defaultRef != null) {
                val value: Any? = defaultRef.value
                draft.__set(propId, if (value is Supplier<*>) value.get() else value)
            } else {
                draft.__set(propId, null)
            }
        }
    }

    fun update(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>
    ): MutationRows {
        if (batch.entities().isEmpty()) {
            return MutationRows.EMPTY
        }
        val type = batch.shape().type
        val inheritanceInfo = type.inheritanceInfo
        val typeChangeAllowed = ctx.options.isTypeChangeAllowed(type)
        if (inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            (inheritanceInfo.rootType !== type || typeChangeAllowed)
        ) {
            return updateJoined(originalIdObjMap, originalKeyObjMap, batch, inheritanceInfo)
        }
        val rowCounts = update(
            originalIdObjMap,
            originalKeyObjMap,
            batch,
            ctx.path.type,
            if (typeChangeAllowed) discriminatorProp(inheritanceInfo) else null,
            if (typeChangeAllowed) null else discriminatorGuardProp(ctx.options, inheritanceInfo, type),
            if (typeChangeAllowed) redundantSingleTableGetters(inheritanceInfo, type) else java.util.Collections.emptyList(),
            ownerAcceptanceRequired,
            false
        )
        if (ownerAcceptanceRequired) {
            return MutationRows.accepted(acceptedOriginalEntities(batch, rowCounts))
        }
        return MutationRows.UNKNOWN
    }

    private fun updateJoined(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch0: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo
    ): MutationRows {
        val sqlClient = ctx.options.sqlClient
        var sample = batch0.entities().iterator().next()
        val rootType = inheritanceInfo.rootType
        var rootShape = joinedRootShape(sqlClient, rootType, sample)
        var rootBatch = batchOf(batch0, rootShape)
        var batch = batch0
        val typeChangeAllowed = ctx.options.isTypeChangeAllowed(batch.shape().type)
        if (typeChangeAllowed && rootShape.idGetters.isEmpty()) {
            fillIds(QueryReason.GET_ID_FOR_KEY_BASE_UPDATE, originalKeyObjMap, rootBatch)
            if (rootBatch.entities().isEmpty()) {
                return MutationRows.EMPTY
            }
            sample = rootBatch.entities().iterator().next()
            rootShape = joinedRootShape(sqlClient, rootType, sample)
            rootBatch = batchOf(batch, rootShape)
        } else if (!typeChangeAllowed &&
            rootShape.idGetters.isEmpty() &&
            !sqlClient.dialect.isIdFetchableByKeyUpdate()
        ) {
            fillIds(QueryReason.GET_ID_FOR_KEY_BASE_UPDATE, originalKeyObjMap, rootBatch)
            if (rootBatch.entities().isEmpty()) {
                return MutationRows.EMPTY
            }
            sample = rootBatch.entities().iterator().next()
            rootShape = joinedRootShape(sqlClient, rootType, sample)
            rootBatch = batchOf(batch, rootShape)
        }
        val typeChangeOldRowMap =
            if (typeChangeAllowed && ctx.trigger != null) {
                findTypeChangeOldRows(rootBatch, inheritanceInfo)
            } else {
                java.util.Collections.emptyMap<Any?, ImmutableSpi>()
            }
        val typeChangeRows =
            if (typeChangeAllowed) {
                if (ctx.trigger != null) {
                    typeChangeRows(typeChangeOldRowMap.values)
                } else {
                    resolveOldTypeForChange(rootBatch, inheritanceInfo)
                }
            } else {
                null
            }
        val acceptanceBatch = rootBatch
        val typeChangeIds: Set<Any?> =
            typeChangeRows?.ids() ?: java.util.Collections.emptySet()
        var acceptedTypeChangeIds: Set<Any?>? = null
        var acceptedTypeChangeRows = typeChangeRows
        if (typeChangeAllowed) {
            if (hasMissingTypeChangeRow(rootBatch, typeChangeIds) && isOptimisticLockActive(rootShape)) {
                throwOptimisticLockErrorForMissingTypeChangeRow(rootBatch, typeChangeIds)
            }
            val acceptedIds = updateRootForTypeChange(
                originalIdObjMap,
                originalKeyObjMap,
                rootBatch,
                rootType,
                batch.shape().type,
                inheritanceInfo,
                typeChangeRows
            )
            acceptedTypeChangeIds = acceptedIds
            fireTypeChangeTriggers(batch, typeChangeOldRowMap, acceptedIds)
            acceptedTypeChangeRows = if (typeChangeRows != null) typeChangeRows.filteredBy(acceptedIds) else null
            rootBatch = batchOfRows(rootBatch, acceptedIds)
            batch = batchOfRows(batch, acceptedIds)
            if (batch.entities().isEmpty()) {
                return MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedIds))
            }
            sample = batch.entities().iterator().next()
        }
        val forceRootOneByOne =
            !typeChangeAllowed &&
                ownerAcceptanceRequired &&
                sqlClient.dialect.isBatchDumb()
        var rootRowCounts = EMPTY_ROW_COUNTS
        if (!typeChangeAllowed) {
            rootRowCounts = update(
                originalIdObjMap,
                originalKeyObjMap,
                rootBatch,
                rootType,
                null,
                discriminatorProp(inheritanceInfo),
                java.util.Collections.emptyList(),
                ownerAcceptanceRequired,
                forceRootOneByOne
            )
        }
        var rootRowCountsReliable = false
        if (typeChangeAllowed) {
            deleteRedundantJoinedRows(batch, inheritanceInfo, acceptedTypeChangeRows)
        } else {
            rootRowCountsReliable =
                rootRowCounts.isNotEmpty() &&
                    (!sqlClient.dialect.isBatchDumb() || forceRootOneByOne)
            if (rootRowCountsReliable) {
                batch = batchOfChangedRows(batch, rootRowCounts)
                if (batch.entities().isEmpty()) {
                    return MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, rootRowCounts))
                }
                sample = batch.entities().iterator().next()
            }
        }
        var previousTableType = rootType
        for (tableType in joinedTableTypes(rootType, batch.shape().type)) {
            val shape = joinedStageShape(sqlClient, previousTableType, tableType, sample)
            val childBatch = batchOf(batch, shape)
            if (typeChangeAllowed) {
                saveJoinedTableForTypeChange(
                    childBatch,
                    tableType,
                    rootType,
                    acceptedTypeChangeRows
                )
            } else {
                updateJoinedChildWithRootGuard(childBatch, tableType, rootType, inheritanceInfo)
            }
            previousTableType = tableType
        }
        return if (typeChangeAllowed) {
            MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedTypeChangeIds!!))
        } else if (rootRowCountsReliable) {
            MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, rootRowCounts))
        } else {
            MutationRows.UNKNOWN
        }
    }

    private fun updateRootForTypeChange(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        rootBatch: Batch<DraftSpi>,
        rootType: ImmutableType,
        targetType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        typeChangeRows: TypeChangeRows?
    ): MutableSet<Any?> {
        if (typeChangeRows == null || typeChangeRows.oldTypeIdMap.isEmpty()) {
            return java.util.Collections.emptySet<Any?>() as MutableSet<Any?>
        }
        val discriminatorProp = discriminatorProp(inheritanceInfo)
        val acceptedIds = LinkedHashSet<Any?>()
        val forceOneByOne = ctx.options.sqlClient.dialect.isBatchDumb()
        for (e in typeChangeRows.oldTypeIdMap.entries) {
            val oldType = e.key
            val groupBatch = batchOfRows(rootBatch, e.value)
            val rowCounts = update(
                originalIdObjMap,
                originalKeyObjMap,
                groupBatch,
                rootType,
                if (oldType !== targetType) discriminatorProp else null,
                discriminatorProp,
                inheritanceInfo.getDiscriminatorValue(oldType),
                java.util.Collections.emptyList(),
                true,
                forceOneByOne,
                false
            )
            collectAcceptedIds(acceptedIds, groupBatch, rowCounts)
        }
        return acceptedIds
    }

    private fun collectAcceptedIds(output: MutableSet<Any?>, batch: Batch<DraftSpi>, rowCounts: IntArray) {
        val idPropId = batch.shape().type.idProp!!.id
        var index = 0
        for (item in batch.entities().items()) {
            if (index < rowCounts.size && rowCounts[index++] != 0) {
                val id = item.getEntity().__get(idPropId)
                if (id != null) {
                    output.add(id)
                }
            }
        }
    }

    private fun collectIds(output: MutableSet<Any?>, batch: Batch<DraftSpi>) {
        val idPropId = batch.shape().type.idProp!!.id
        for (draft in batch.entities()) {
            val id = draft.__get(idPropId)
            if (id != null) {
                output.add(id)
            }
        }
    }

    private fun findTypeChangeOldRows(
        rootBatch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo
    ): Map<Any?, ImmutableSpi> {
        val ids = LinkedHashSet<Any?>((rootBatch.entities().size * 4 + 2) / 3)
        val idPropId = inheritanceInfo.rootType.idProp!!.id
        for (draft in rootBatch.entities()) {
            val id = draft.__get(idPropId)
            if (id != null) {
                ids.add(id)
            }
        }
        if (ids.isEmpty()) {
            return java.util.Collections.emptyMap()
        }
        val sqlClient = ctx.options.sqlClient
        val oldRowMap = LinkedHashMap<Any?, ImmutableSpi>()
        val oldRows = PolymorphicEntityReadPlan.readByIds(
            sqlClient,
            ctx.con,
            inheritanceInfo.rootType,
            QueryReason.TRIGGER,
            ids,
            ctx.options.exceptionTranslator
        )
        for (oldRow in oldRows) {
            oldRowMap[oldRow.__get(oldRow.__type().idProp!!.id)] = oldRow
        }
        return oldRowMap
    }

    private fun typeChangeRows(oldRows: Collection<ImmutableSpi>): TypeChangeRows {
        if (oldRows.isEmpty()) {
            return TypeChangeRows.EMPTY
        }
        val oldTypeIdMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
        for (oldRow in oldRows) {
            oldTypeIdMap
                .computeIfAbsent(oldRow.__type()) { LinkedHashSet() }
                .add(oldRow.__get(oldRow.__type().idProp!!.id))
        }
        return TypeChangeRows(oldTypeIdMap)
    }

    private fun fireTypeChangeTriggers(
        batch: Batch<DraftSpi>,
        oldRowMap: Map<Any?, ImmutableSpi>,
        acceptedIds: Set<Any?>
    ) {
        val trigger = ctx.trigger
        if (trigger == null || acceptedIds.isEmpty()) {
            return
        }
        val idPropId = batch.shape().type.idProp!!.id
        for (draft in batch.entities()) {
            val id = draft.__get(idPropId)
            if (!acceptedIds.contains(id)) {
                continue
            }
            val oldRow = oldRowMap[id]
            if (isTypeChangeEventRequired(oldRow, draft)) {
                trigger.modifyEntityTable(oldRow, draft)
            }
        }
    }

    private fun isTypeChangeEventRequired(oldRow: ImmutableSpi?, newRow: DraftSpi): Boolean {
        if (oldRow == null || oldRow.__type() !== newRow.__type()) {
            return true
        }
        for (prop in newRow.__type().props.values) {
            if (prop.isId || !prop.isColumnDefinition) {
                continue
            }
            val propId = prop.id
            if (!newRow.__isLoaded(propId)) {
                continue
            }
            if (!oldRow.__isLoaded(propId)) {
                return true
            }
            if (oldRow.__get(propId) != newRow.__get(propId)) {
                return true
            }
        }
        return false
    }

    private fun isOptimisticLockActive(rootShape: Shape): Boolean {
        if (ctx.options.getOptimisticLockCondition(ctx.path.type) != null) {
            return optimisticLockPredicate() != null || optimisticLockVersionGetter(rootShape) != null
        }
        return optimisticLockVersionGetter(rootShape) != null
    }

    private fun optimisticLockVersionGetter(shape: Shape): PropertyGetter? {
        return if (ctx.options.versionMode == VersionMode.ASSIGNMENT) null else shape.versionGetter
    }

    private fun hasMissingTypeChangeRow(rootBatch: Batch<DraftSpi>, acceptedIds: Set<Any?>): Boolean {
        val idPropId = rootBatch.shape().type.idProp!!.id
        for (draft in rootBatch.entities()) {
            if (!acceptedIds.contains(draft.__get(idPropId))) {
                return true
            }
        }
        return false
    }

    private fun throwOptimisticLockErrorForMissingTypeChangeRow(
        rootBatch: Batch<DraftSpi>,
        acceptedIds: Set<Any?>
    ) {
        val idPropId = rootBatch.shape().type.idProp!!.id
        for (draft in rootBatch.entities()) {
            if (!acceptedIds.contains(draft.__get(idPropId))) {
                ctx.throwOptimisticLockError(draft)
            }
        }
    }

    private fun saveJoinedTableForTypeChange(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        rootType: ImmutableType,
        typeChangeRows: TypeChangeRows?
    ) {
        if (ctx.trigger == null && ctx.options.sqlClient.dialect.isUpsertSupported()) {
            upsert(batch, tableType, null, false, null, java.util.Collections.emptyList(), false, false)
            return
        }
        val existingIds = oldTypeJoinedTableIds(rootType, tableType, typeChangeRows)
        val existingEntities = EntityList<DraftSpi>()
        val missingEntities = EntityList<DraftSpi>()
        val idPropId = tableType.idProp!!.id
        for (draft in batch.entities()) {
            if (existingIds.contains(draft.__get(idPropId))) {
                existingEntities.add(draft)
            } else {
                missingEntities.add(draft)
            }
        }
        if (!existingEntities.isEmpty()) {
            update(
                null,
                null,
                batchOf(batch, batch.shape(), existingEntities),
                tableType,
                null,
                null,
                null,
                java.util.Collections.emptyList(),
                false,
                false,
                false
            )
        }
        if (!missingEntities.isEmpty()) {
            insert(batchOf(batch, batch.shape(), missingEntities), tableType, null, false)
        }
    }

    private fun oldTypeJoinedTableIds(
        rootType: ImmutableType,
        tableType: ImmutableType,
        typeChangeRows: TypeChangeRows?
    ): Set<Any?> {
        if (typeChangeRows == null || typeChangeRows.oldTypeIdMap.isEmpty()) {
            return java.util.Collections.emptySet()
        }
        val ids = LinkedHashSet<Any?>()
        for (e in typeChangeRows.oldTypeIdMap.entries) {
            if (joinedTableTypes(rootType, e.key).contains(tableType)) {
                ids.addAll(e.value)
            }
        }
        return ids
    }

    private fun resolveOldTypeForChange(
        rootBatch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo
    ): TypeChangeRows {
        val rootType = inheritanceInfo.rootType
        val ids = LinkedHashSet<Any?>((rootBatch.entities().size * 4 + 2) / 3)
        val idPropId = rootType.idProp!!.id
        for (draft in rootBatch.entities()) {
            val id = draft.__get(idPropId)
            if (id != null) {
                ids.add(id)
            }
        }
        if (ids.isEmpty()) {
            return TypeChangeRows.EMPTY
        }
        val sqlClient = ctx.options.sqlClient
        val strategy = sqlClient.metadataStrategy
        val idProp = rootType.idProp!!
        val discriminatorProp = inheritanceInfo.discriminatorProp
        val discriminatorColumnName = discriminatorProp.getStorage<SingleColumn>(strategy)!!.name
        val builder = SqlBuilder(AstContext(sqlClient))
        builder.sql("select ")
            .definition(idProp.getStorage<ColumnDefinition>(strategy)!!)
            .sql(", ")
            .sql(discriminatorColumnName)
            .sql(" from ")
            .sql(rootType.getTableName(strategy))
            .sql(" where ")
        ComparisonPredicates.renderIn(
            false,
            ValueGetter.valueGetters(sqlClient, idProp),
            ids,
            builder
        )
        builder.sql(" order by ")
            .definition(idProp.getStorage<ColumnDefinition>(strategy)!!)
        val tuple = builder.build()
        val idReader = sqlClient.getReader(idProp)
        val discriminatorReader = sqlClient.getReader(discriminatorProp)
        val discriminatorTypeMap = inheritanceInfo.discriminatorTypeMap
        return sqlClient.executor.execute(
            Executor.Args<TypeChangeRows>(
                sqlClient,
                ctx.con,
                tuple._1,
                tuple._2,
                tuple._3,
                ExecutionPurpose.command(QueryReason.RESOLVE_OLD_TYPE_FOR_CHANGE),
                ctx.options.exceptionTranslator,
                null,
                SqlFunction<PreparedStatement, TypeChangeRows> { stmt, _ ->
                    val oldTypeIdMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
                    val readerContext = Reader.Context(null, sqlClient)
                    val rs = stmt.executeQuery()
                    try {
                        while (rs.next()) {
                            readerContext.resetCol()
                            val id = idReader!!.read(rs, readerContext)
                            val discriminator = discriminatorReader!!.read(rs, readerContext)
                            val oldType = discriminatorTypeMap[discriminator]
                            if (oldType == null) {
                                throw ExecutionException(
                                    "Cannot change type for joined inheritance rows, " +
                                        "the discriminator value \"" +
                                        discriminator +
                                        "\" of column \"" +
                                        discriminatorColumnName +
                                        "\" is not mapped by \"" +
                                        rootType +
                                        "\""
                                )
                            }
                            oldTypeIdMap
                                .computeIfAbsent(oldType) { LinkedHashSet() }
                                .add(id)
                        }
                    } finally {
                        rs.close()
                    }
                    if (oldTypeIdMap.isEmpty()) {
                        TypeChangeRows.EMPTY
                    } else {
                        TypeChangeRows(oldTypeIdMap)
                    }
                }
            )
        )
    }

    private fun update(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        discriminatorGuardProp: ImmutableProp?,
        nullGetters: List<PropertyGetter>,
        forceAllRows: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        return update(
            originalIdObjMap,
            originalKeyObjMap,
            batch,
            tableType,
            discriminatorProp,
            discriminatorGuardProp,
            null,
            nullGetters,
            forceAllRows,
            forceOneByOne,
            true
        )
    }

    private fun update(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        discriminatorGuardProp: ImmutableProp?,
        discriminatorGuardValue: Any?,
        nullGetters: List<PropertyGetter>,
        forceAllRows: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        return update(
            originalIdObjMap,
            originalKeyObjMap,
            batch,
            tableType,
            discriminatorProp,
            discriminatorGuardProp,
            discriminatorGuardValue,
            nullGetters,
            forceAllRows,
            forceOneByOne,
            true
        )
    }

    private fun update(
        originalIdObjMap: Map<Any?, ImmutableSpi>?,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        discriminatorGuardProp: ImmutableProp?,
        discriminatorGuardValue: Any?,
        nullGetters: List<PropertyGetter>,
        forceAllRows: Boolean,
        forceOneByOne: Boolean,
        fireTrigger: Boolean
    ): IntArray {
        val shape = batch.shape()
        val implicitKeyProps = implicitKeyProps(discriminatorGuardProp)
        validate(shape, false, implicitKeyProps)
        val group = if (shape.idGetters.isEmpty()) {
            shape.group(ctx.options.getKeyMatcher(shape.type), implicitKeyProps)
        } else {
            null
        }
        val keyProps = group?.props
        val sqlClient = ctx.options.sqlClient
        val idGetters = Shape.fullOf(sqlClient, shape.type.javaClass).idGetters
        if (group != null && idGetters.size > 1) {
            throw IllegalArgumentException(
                "Cannot update batch whose shape does not have id " +
                    "when id property is embeddable"
            )
        }
        val optimisticLockPredicate = optimisticLockPredicate()
        val updateWherePredicate = if (ctx.updateWhereEnabled) {
            ctx.updateWherePredicate
        } else {
            null
        }
        val versionGetter = optimisticLockVersionGetter(shape)
        val hasOptimisticLock = optimisticLockPredicate != null || versionGetter != null
        if (hasOptimisticLock && keyProps != null) {
            throw IllegalArgumentException(
                "Cannot update batch whose shape does not have id " +
                    "when optimistic lock is required"
            )
        }

        if (batch.entities().isEmpty()) {
            return EMPTY_ROW_COUNTS
        }

        if (!forceAllRows &&
            !hasOptimisticLock &&
            ctx.options.isIdOnlyAsReference(ctx.path.prop) &&
            ctx.options.getUnloadedVersionBehavior(shape.type) == UnloadedVersionBehavior.IGNORE &&
            shape.isIdOnly
        ) {
            return EMPTY_ROW_COUNTS
        }

        val changedProps: MutableSet<ImmutableProp>? =
            if (originalIdObjMap != null || originalKeyObjMap != null) {
                LinkedHashSet()
            } else {
                null
            }
        val upsertMask: UpsertMask<*>?
        val conflictProps: List<ImmutableProp>
        if (batch.originalMode() == SaveMode.UPSERT) {
            upsertMask = ctx.options.getUpsertMask(ctx.path.type)
            if (batch.shape().idGetters.isNotEmpty()) {
                conflictProps = java.util.Collections.singletonList(batch.shape().type.idProp!!)
            } else {
                conflictProps = MutationKeys.keyAndLogicalDeletedProps(batch.shape().type, keyProps!!)
            }
        } else {
            upsertMask = null
            conflictProps = java.util.Collections.emptyList()
        }

        val updatedGetters = ArrayList<PropertyGetter>()
        for (getter in shape.getters) {
            if (!getter.isUpdatable(conflictProps, upsertMask)) {
                continue
            }
            val prop = getter.prop()
            if (prop.isId) {
                continue
            }
            if (prop.isVersion &&
                optimisticLockPredicate == null &&
                ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK
            ) {
                continue
            }
            if (!prop.isColumnDefinition) {
                continue
            }
            if (keyProps != null && (keyProps.contains(prop) ||
                    prop.isLogicalDeleted && MutationKeys.activeStateKeyProp(shape.type) != null)
            ) {
                continue
            }
            changedProps?.add(prop)
            updatedGetters.add(getter)
        }
        val assignments = SaveAssignments.of(ctx, shape, tableType, updatedGetters)
        var hasCustomAssignments = false
        var allRows = forceAllRows
        for (assignment in assignments) {
            if (assignment.value != null) {
                hasCustomAssignments = true
                allRows = true
                break
            }
        }
        val versionUpdateRequired = isVersionUpdateRequired(versionGetter)
        var fakeUpdate = false
        if (updatedGetters.isEmpty() &&
            discriminatorProp == null &&
            nullGetters.isEmpty() &&
            !versionUpdateRequired
        ) {
            if (hasOptimisticLock) {
                if (allRows || discriminatorGuardProp != null) {
                    fakeUpdate = true
                } else {
                    return EMPTY_ROW_COUNTS
                }
            } else {
                if (!allRows) {
                    if (keyProps != null) {
                        fillIds(QueryReason.GET_ID_WHEN_UPDATE_NOTHING, originalKeyObjMap, batch)
                    }
                    return EMPTY_ROW_COUNTS
                }
                fakeUpdate = true
            }
        }
        if (keyProps != null && !sqlClient.dialect.isIdFetchableByKeyUpdate()) {
            fillIds(QueryReason.GET_ID_FOR_KEY_BASE_UPDATE, originalKeyObjMap, batch)
            if (batch.entities().isEmpty()) {
                return EMPTY_ROW_COUNTS
            }
        }
        val trigger = if (fireTrigger) ctx.trigger else null
        val unchangedVersionProp = unchangedVersionProp(updatedGetters)
        var entities: EntityCollection<DraftSpi>? =
            if (changedProps != null) {
                EntityList(batch.entities().size)
            } else {
                null
            }
        // Drafts keep being mutated in place after this point (id/version filled in
        // below, and possibly reshaped later by `Saver.fetchImpl`/`replaceDraft` to
        // match an explicitly requested `Fetcher`). Recording trigger events must be
        // deferred until the draft reflects its final, post-execution state, so we
        // only remember which (oldRow, draft) pairs need an event here.
        val pendingTriggerData: MutableList<Array<Any?>>? = if (trigger != null) ArrayList() else null
        if (entities != null || trigger != null) {
            if (keyProps != null) {
                val subMap = if (originalIdObjMap != null) {
                    originalKeyObjMap!![group] ?: java.util.Collections.emptyMap()
                } else {
                    java.util.Collections.emptyMap()
                }
                for (draft in batch.entities()) {
                    val oldRow = subMap[Keys.matchingKeyOf(draft, keyProps)]
                    restoreUnchangedVersion(draft, oldRow, unchangedVersionProp)
                    if (hasCustomAssignments || fakeUpdate || isChanged(changedProps!!, oldRow, draft)) {
                        pendingTriggerData?.add(arrayOf<Any?>(oldRow, draft))
                        if (entities != null) {
                            (entities as MutableCollection<DraftSpi>).add(draft)
                        }
                    }
                }
            } else {
                val idPropId = ctx.path.type.idProp!!.id
                for (draft in batch.entities()) {
                    val oldRow = if (originalIdObjMap != null) {
                        originalIdObjMap[draft.__get(idPropId)]
                    } else {
                        null
                    }
                    restoreUnchangedVersion(draft, oldRow, unchangedVersionProp)
                    if (hasCustomAssignments || fakeUpdate || isChanged(changedProps!!, oldRow, draft) || hasOptimisticLock) {
                        pendingTriggerData?.add(arrayOf<Any?>(oldRow, draft))
                        if (entities != null) {
                            (entities as MutableCollection<DraftSpi>).add(draft)
                        }
                    }
                }
            }
        }
        val finalEntities: EntityCollection<DraftSpi> =
            if (allRows || entities == null) batch.entities() else entities
        val returning = SaveReturning.forUpdate(
            ctx,
            shape,
            finalEntities,
            assignments,
            discriminatorProp,
            discriminatorGuardProp,
            discriminatorGuardValue,
            nullGetters,
            null,
            keyProps,
            updateWherePredicate,
            optimisticLockPredicate,
            versionGetter,
            fakeUpdate,
            forceOneByOne
        )
        var rowCounts: IntArray
        if (returning != null) {
            rowCounts = returning.executeUpdate(finalEntities)
        } else {
            val builder = BatchSqlBuilder(
                sqlClient,
                finalEntities.size < 2 || ctx.options.isBatchForbidden || forceOneByOne
            )
            val updateContext = UpdateContextImpl(
                builder,
                tableType,
                shape,
                Shape.fullOf(sqlClient, shape.type.javaClass).idGetters[0],
                keyProps,
                assignments,
                discriminatorProp,
                discriminatorGuardProp,
                discriminatorGuardValue,
                nullGetters,
                updateWherePredicate,
                optimisticLockPredicate,
                versionGetter,
                fakeUpdate
            )
            sqlClient.dialect.update(updateContext)
            rowCounts = executeAndGetRowCounts(
                builder,
                shape,
                finalEntities,
                true,
                false,
                forceOneByOne
            )
            unloadCustomAssignmentTargets(finalEntities, rowCounts, assignments)
        }
        if (versionGetter != null || optimisticLockPredicate != null) {
            var index = 0
            for (row in finalEntities) {
                if (rowCounts[index++] == 0) {
                    ctx.throwOptimisticLockError(row)
                }
            }
        }
        if (pendingTriggerData != null) {
            materializeCustomAssignmentTargets(shape.type, finalEntities, rowCounts, assignments)
            for (pair in pendingTriggerData) {
                trigger!!.modifyEntityTable(pair[0], pair[1])
            }
        }
        AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount(rowCounts))
        return rowCounts
    }

    private fun isVersionUpdateRequired(versionGetter: PropertyGetter?): Boolean {
        if (ctx.options.versionMode == VersionMode.ASSIGNMENT) {
            return false
        }
        if (versionGetter != null) {
            return true
        }
        val versionProp = ctx.path.type.versionProp
        return versionProp != null &&
            ctx.options.getUnloadedVersionBehavior(ctx.path.type) == UnloadedVersionBehavior.INCREASE
    }

    @Suppress("UNCHECKED_CAST")
    private fun fillIds(
        queryReason: QueryReason,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>
    ) {
        val rowCounts = fillIdsAndGetRowCounts(queryReason, originalKeyObjMap, batch)
        var index = 0
        val itr = (batch.entities() as MutableCollection<DraftSpi>).iterator()
        while (itr.hasNext()) {
            itr.next()
            if (index >= rowCounts.size || rowCounts[index++] == 0) {
                itr.remove()
            }
        }
    }

    private fun fillIdsAndGetRowCounts(
        queryReason: QueryReason,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>
    ): IntArray {
        return fillIdsAndGetRowCounts(queryReason, originalKeyObjMap, batch, java.util.Collections.emptyList())
    }

    @Suppress("UNCHECKED_CAST")
    private fun fillIdsAndGetRowCounts(
        queryReason: QueryReason,
        originalKeyObjMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>>?,
        batch: Batch<DraftSpi>,
        resultProps: List<ImmutableProp>
    ): IntArray {
        val group = batch.shape().group(
            ctx.options.getKeyMatcher(ctx.path.type)
        )!!
        val keyProps = group.props
        val keyMap: Map<KeyMatcher.Group, Map<Any?, ImmutableSpi>> =
            originalKeyObjMap ?: run {
                var fetcher: Fetcher<ImmutableSpi> = FetcherImpl<ImmutableSpi>(
                    ctx.path.type.javaClass as Class<ImmutableSpi>
                )
                for (keyProp in keyProps) {
                    if (keyProp.isReference(TargetLevel.ENTITY)) {
                        fetcher = fetcher.add(keyProp.name, IdOnlyFetchType.RAW)
                    } else {
                        fetcher = fetcher.add(keyProp.name)
                    }
                }
                for (prop in resultProps) {
                    fetcher = fetcher.add(prop.name)
                }
                Rows.findMapByKeys(
                    ctx,
                    queryReason,
                    fetcher,
                    batch.entities()
                )
            }
        val subMap = keyMap[group] ?: java.util.Collections.emptyMap()
        val idPropId = ctx.path.type.idProp!!.id
        val rowCounts = IntArray(batch.entities().size)
        var index = 0
        for (item in batch.entities().items()) {
            val row = subMap[Keys.matchingKeyOf(item.getEntity(), keyProps)]
            if (row != null) {
                for (draft in item.getOriginalEntities()) {
                    draft.__set(idPropId, row.__get(idPropId))
                    for (prop in resultProps) {
                        draft.__set(prop.id, row.__get(prop.id))
                    }
                    if (resultProps.isNotEmpty()) {
                        ctx.addSaveResultCoverage(draft, resultProps)
                        ctx.addSaveResultCoverage(draft, keyProps)
                    }
                }
                rowCounts[index] = 1
            }
            index++
        }
        return rowCounts
    }

    fun upsert(batch: Batch<DraftSpi>, ignoreUpdate: Boolean): MutationRows {
        if (batch.entities().isEmpty()) {
            return MutationRows.EMPTY
        }
        val type = batch.shape().type
        val inheritanceInfo = type.inheritanceInfo
        val typeChangeAllowed = ctx.options.isTypeChangeAllowed(type) && !ignoreUpdate
        if (inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            (inheritanceInfo.rootType !== type || typeChangeAllowed)
        ) {
            return upsertJoined(batch, inheritanceInfo, ignoreUpdate)
        }
        val discriminatorGuardProp =
            if (typeChangeAllowed) {
                null
            } else {
                discriminatorGuardProp(ctx.options, inheritanceInfo, type)
            }
        val rowCounts = upsert(
            batch,
            ctx.path.type,
            discriminatorProp(inheritanceInfo),
            typeChangeAllowed,
            discriminatorGuardProp,
            if (typeChangeAllowed) redundantSingleTableGetters(inheritanceInfo, type) else java.util.Collections.emptyList(),
            ignoreUpdate,
            ctx.options.isForceMatchedUpdate && !ignoreUpdate
        )
        if (ownerAcceptanceRequired) {
            // An unconditional upsert accepts every row. Some drivers can report 0 for a matched
            // self-assignment, so the physical changed-row count is not an acceptance signal here.
            if (!ignoreUpdate &&
                !ctx.updateWhereEnabled &&
                discriminatorGuardProp == null &&
                ctx.options.getOptimisticLockCondition(type) == null &&
                (ctx.options.versionMode == VersionMode.ASSIGNMENT || batch.shape().versionGetter == null)
            ) {
                return MutationRows.UNKNOWN
            }
            return MutationRows.accepted(acceptedOriginalEntities(batch, rowCounts))
        }
        return MutationRows.UNKNOWN
    }

    private fun upsertJoined(
        batch0: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo,
        ignoreUpdate: Boolean
    ): MutationRows {
        val sqlClient = ctx.options.sqlClient
        var sample = batch0.entities().iterator().next()
        val rootType = inheritanceInfo.rootType
        val rootShape = joinedRootShape(sqlClient, rootType, sample)
        var rootBatch = batchOf(batch0, rootShape)
        var batch = batch0
        val typeChangeAllowed = ctx.options.isTypeChangeAllowed(batch.shape().type) && !ignoreUpdate
        if (typeChangeAllowed && rootShape.idGetters.isEmpty()) {
            fillIdsAndGetRowCounts(
                QueryReason.GET_ID_FOR_KEY_BASE_UPSERT,
                null,
                rootBatch
            )
        }
        val typeChangeOldRowMap =
            if (typeChangeAllowed && ctx.trigger != null) {
                findTypeChangeOldRows(rootBatch, inheritanceInfo)
            } else {
                java.util.Collections.emptyMap<Any?, ImmutableSpi>()
            }
        val typeChangeRows =
            if (typeChangeAllowed) {
                if (ctx.trigger != null) {
                    typeChangeRows(typeChangeOldRowMap.values)
                } else {
                    resolveOldTypeForChange(rootBatch, inheritanceInfo)
                }
            } else {
                null
            }
        val forceRootOneByOne =
            !typeChangeAllowed &&
                sqlClient.dialect.isBatchDumb()
        var rootRowCounts = EMPTY_ROW_COUNTS
        var acceptedTypeChangeIds: Set<Any?>? = null
        var acceptedTypeChangeRows = typeChangeRows
        var acceptanceBatch = rootBatch
        if (typeChangeAllowed) {
            val existingIds: Set<Any?> =
                typeChangeRows?.ids() ?: java.util.Collections.emptySet()
            val acceptedIds = updateRootForTypeChange(
                null,
                null,
                rootBatch,
                rootType,
                batch.shape().type,
                inheritanceInfo,
                typeChangeRows
            )
            acceptedTypeChangeIds = acceptedIds
            val missingRootBatch = batchOfRowsNotIn(rootBatch, existingIds)
            if (missingRootBatch.entities().isNotEmpty()) {
                if (ctx.trigger != null) {
                    insert(
                        missingRootBatch,
                        rootType,
                        discriminatorProp(inheritanceInfo),
                        false
                    )
                    collectIds(acceptedIds, missingRootBatch)
                } else {
                    val insertedRowCounts = upsert(
                        missingRootBatch,
                        rootType,
                        discriminatorProp(inheritanceInfo),
                        false,
                        null,
                        java.util.Collections.emptyList(),
                        true,
                        false,
                        sqlClient.dialect.isBatchDumb()
                    )
                    collectAcceptedIds(acceptedIds, missingRootBatch, insertedRowCounts)
                }
            }
            fireTypeChangeTriggers(batch, typeChangeOldRowMap, acceptedIds)
            acceptedTypeChangeRows = if (typeChangeRows != null) typeChangeRows.filteredBy(acceptedIds) else null
            rootBatch = batchOfRows(rootBatch, acceptedIds)
            batch = batchOfRows(batch, acceptedIds)
            if (batch.entities().isEmpty()) {
                return MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedIds))
            }
            sample = batch.entities().iterator().next()
        } else {
            rootRowCounts = upsert(
                rootBatch,
                rootType,
                discriminatorProp(inheritanceInfo),
                false,
                discriminatorProp(inheritanceInfo),
                java.util.Collections.emptyList(),
                ignoreUpdate,
                !ignoreUpdate,
                forceRootOneByOne
            )
            if (forceRootOneByOne && !ignoreUpdate && rootShape.idGetters.isEmpty()) {
                rootRowCounts = fillIdsAndGetRowCounts(
                    QueryReason.GET_ID_FOR_KEY_BASE_UPSERT,
                    null,
                    rootBatch
                )
            }
        }
        var acceptedRowCounts: IntArray? = null
        if (typeChangeAllowed) {
            deleteRedundantJoinedRows(batch, inheritanceInfo, acceptedTypeChangeRows)
        } else {
            acceptedRowCounts = rootRowCounts
            acceptanceBatch = rootBatch
            batch = batchOfChangedRows(batch, rootRowCounts)
            if (batch.entities().isEmpty()) {
                return MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedRowCounts))
            }
            sample = batch.entities().iterator().next()
        }
        var previousTableType = rootType
        for (tableType in joinedTableTypes(rootType, batch.shape().type)) {
            val shape = joinedStageShape(sqlClient, previousTableType, tableType, sample)
            val childBatch = batchOf(batch, shape)
            if (typeChangeAllowed) {
                saveJoinedTableForTypeChange(
                    childBatch,
                    tableType,
                    rootType,
                    acceptedTypeChangeRows
                )
            } else if (ignoreUpdate) {
                insert(childBatch, tableType, null)
            } else {
                upsert(childBatch, tableType, null, false, null, java.util.Collections.emptyList(), false, false)
            }
            previousTableType = tableType
        }
        return if (acceptedRowCounts != null) {
            MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedRowCounts))
        } else {
            MutationRows.accepted(acceptedOriginalEntities(acceptanceBatch, acceptedTypeChangeIds!!))
        }
    }

    private fun updateJoinedChildWithRootGuard(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo
    ) {
        val updatedGetters = ArrayList<PropertyGetter>()
        for (getter in batch.shape().getters) {
            val prop = getter.prop()
            if (!prop.isId && prop.isColumnDefinition) {
                updatedGetters.add(getter)
            }
        }
        if (updatedGetters.isEmpty()) {
            return
        }
        val sqlClient = ctx.options.sqlClient
        val returning = SaveReturning.forUpdate(
            ctx,
            batch.shape(),
            batch.entities(),
            SaveAssignments.of(ctx, batch.shape(), tableType, updatedGetters),
            null,
            null,
            null,
            java.util.Collections.emptyList(),
            SaveReturningUpdateCondition.joinedChildGuard(sqlClient, rootType, tableType, inheritanceInfo),
            null,
            null,
            null,
            null,
            false,
            false
        )
        if (returning != null) {
            val rowCounts = returning.executeUpdate(batch.entities())
            AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount(rowCounts))
            return
        }
        val strategy = sqlClient.metadataStrategy
        val idGetters = Shape.fullOf(sqlClient, tableType.javaClass).idGetters
        val discriminatorGetter = discriminatorGetterForBatch(batch, inheritanceInfo)
        val childTableName = tableType.getTableName(strategy)

        val builder = BatchSqlBuilder(
            sqlClient,
            batch.entities().size < 2 || ctx.options.isBatchForbidden
        )
        builder.sql("update ")
            .sql(childTableName)
            .enter(AbstractSqlBuilder.ScopeType.SET)
        for (assignment in SaveAssignments.of(ctx, batch.shape(), tableType, updatedGetters)) {
            val getter = assignment.target
            builder.separator()
                .sql(getter)
                .sql(" = ")
            Operator.renderAssignmentValue(builder, assignment, "", "", null, "")
        }
        builder.leave()
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
        for (idGetter in idGetters) {
            builder.separator()
                .sql(idGetter)
                .sql(" = ")
                .variable(idGetter)
        }
        builder.separator()
        InheritanceMutationUtils.renderJoinedChildRootGuard(
            builder,
            sqlClient,
            rootType,
            inheritanceInfo,
            idGetters,
            discriminatorGetter
        )
        builder.leave()
        val rowCount = execute(builder, batch, true, false)
        AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount)
    }

    private fun discriminatorGetterForBatch(
        batch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo
    ): PropertyGetter {
        return PropertyGetter
            .propertyGetters(
                ctx.options.sqlClient,
                inheritanceInfo.getDiscriminatorProp(batch.shape().type)
            )[0]
    }

    private fun upsert(
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        updateDiscriminator: Boolean,
        discriminatorGuardProp: ImmutableProp?,
        nullGetters: List<PropertyGetter>,
        ignoreUpdate: Boolean,
        forceMatchedUpdate: Boolean
    ): IntArray {
        return upsert(
            batch,
            tableType,
            discriminatorProp,
            updateDiscriminator,
            discriminatorGuardProp,
            nullGetters,
            ignoreUpdate,
            forceMatchedUpdate,
            false
        )
    }

    private fun upsert(
        batch0: Batch<DraftSpi>,
        tableType: ImmutableType,
        discriminatorProp: ImmutableProp?,
        updateDiscriminator: Boolean,
        discriminatorGuardProp: ImmutableProp?,
        nullGetters: List<PropertyGetter>,
        ignoreUpdate: Boolean,
        forceMatchedUpdate: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        var batch = batch0
        val implicitKeyProps = implicitKeyProps(discriminatorGuardProp)
        validate(batch.shape(), false, implicitKeyProps)
        if (batch.entities().isEmpty()) {
            return EMPTY_ROW_COUNTS
        }
        if (ctx.trigger != null) {
            throw AssertionError(
                "Internal bug: " +
                    "Upsert cannot be called if the trigger is not null"
            )
        }

        val sqlClient = ctx.options.sqlClient
        val fullShape = Shape.fullOf(sqlClient, tableType.javaClass)
        val inheritanceInfo = tableType.inheritanceInfo
        val defaultGetters = ArrayList<PropertyGetter>()
        for (getter in fullShape.columnDefinitionGetters) {
            if ((inheritanceInfo == null || inheritanceInfo.isPropAvailableInTable(getter.prop(), tableType)) &&
                getter.metadata().hasDefaultValue &&
                !batch.shape().contains(getter)
            ) {
                defaultGetters.add(getter)
            }
        }
        // Matching is determined by the input shape, before a client generator supplies insert ids.
        val matchByKey = batch.shape().idGetters.isEmpty() || ctx.options.isKeyBasedConflict(tableType)
        var userGeneratedIds = false
        var sequenceIdGenerator: SequenceIdGenerator? = null
        if (batch.shape().idGetters.isEmpty()) {
            val idGenerator = sqlClient.generatorContext.getIdGenerator(tableType)
            if (idGenerator is UserIdGenerator<*>) {
                userGeneratedIds = true
                val idPropId = batch.shape().type.idProp!!.id
                for (item in batch.entities().items()) {
                    val id = (idGenerator as UserIdGenerator<*>).generate(batch.shape().type.javaClass)
                    for (draft in item.getOriginalEntities()) {
                        draft.__set(idPropId, id)
                    }
                }
                batch = batchOf(batch, batch.shape().withId(sqlClient))
            } else if (idGenerator is SequenceIdGenerator) {
                sequenceIdGenerator = idGenerator
            } else if (idGenerator !is IdentityIdGenerator) {
                ctx.throwIllegalIdGenerator(
                    "In order to upsert object without id, " +
                        "the id generator must be UserIdGenerator, IdentityIdGenerator or SequenceIdGenerator"
                )
            }
        }

        val conflictProps: List<ImmutableProp>
        val conflictGetters: List<PropertyGetter>
        val conflictPredicate: LogicalDeletedInfo?
        val resolveIdByKey = batch.shape().idGetters.isNotEmpty() && matchByKey
        if (!matchByKey) {
            conflictProps = java.util.Collections.singletonList(batch.shape().type.idProp!!)
            conflictGetters = batch.shape().idGetters
            conflictPredicate = null
        } else {
            val keyProps = batch.shape().keyProps(
                ctx.options.getKeyMatcher(tableType),
                implicitKeyProps
            )
            val logicalDeletedInfo = batch.shape().type.logicalDeletedInfo
            val filteredLogicalDeletedKey =
                MutationKeys.logicalDeletedConflictPredicate(batch.shape().type) != null
            conflictProps = MutationKeys.keyAndLogicalDeletedProps(batch.shape().type, keyProps)
            val getters = ArrayList<PropertyGetter>()
            for (getter in fullShape.getters) {
                if (keyProps.contains(getter.prop())) {
                    getters.add(getter)
                } else if (!filteredLogicalDeletedKey && getter.prop().isLogicalDeleted) {
                    getters.add(getter)
                }
            }
            conflictGetters = getters
            conflictPredicate = if (filteredLogicalDeletedKey) logicalDeletedInfo else null
        }
        val upsertMask = ctx.options.getUpsertMask(tableType)
        val insertedGetters = ArrayList<PropertyGetter>()
        for (getter in batch.shape().columnDefinitionGetters) {
            if (getter.prop().isId || getter.isInsertable(conflictProps, upsertMask)) {
                insertedGetters.add(getter)
            }
        }
        for (getter in defaultGetters) {
            if (getter.isInsertable(conflictProps, upsertMask)) {
                insertedGetters.add(getter)
            }
        }

        val updatedGetters = ArrayList<PropertyGetter>()
        if (!ignoreUpdate) {
            for (getter in batch.shape().columnDefinitionGetters) {
                if (!getter.prop().isId && getter.isUpdatable(conflictProps, upsertMask)) {
                    updatedGetters.add(getter)
                }
            }
        }
        val assignments = SaveAssignments.of(ctx, batch.shape(), tableType, updatedGetters)
        if (!forceMatchedUpdate &&
            !ctx.updateWhereEnabled &&
            ctx.options.isIdOnlyAsReference(ctx.path.prop) &&
            batch.shape().isIdOnly &&
            assignments.isEmpty()
        ) {
            return EMPTY_ROW_COUNTS
        }

        val optimisticLockPredicate = optimisticLockPredicate()
        val updateWherePredicate = if (ctx.updateWhereEnabled) {
            ctx.updateWherePredicate
        } else {
            null
        }
        val versionGetter = optimisticLockVersionGetter(batch.shape())

        val returning = SaveReturning.forUpsert(
            ctx,
            batch,
            tableType,
            if (batch.shape().idGetters.isEmpty()) batch.shape().type.idProp else null,
            sequenceIdGenerator,
            insertedGetters,
            discriminatorProp,
            updateDiscriminator,
            discriminatorGuardProp,
            nullGetters,
            conflictGetters,
            conflictPredicate,
            assignments,
            ignoreUpdate,
            updateWherePredicate,
            optimisticLockPredicate,
            versionGetter,
            forceMatchedUpdate || updateWherePredicate != null,
            forceOneByOne
        )
        if (returning != null) {
            val rowCounts = returning.executeUpsert(batch.entities())
            if (userGeneratedIds) {
                unloadRejectedGeneratedIds(batch, rowCounts)
            }
            val versionProp = batch.shape().type.versionProp
            if (versionProp == null || !returning.returningProps.contains(versionProp)) {
                unloadUnchangedVersion(batch.entities(), updatedGetters)
            }
            AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount(rowCounts))
            return rowCounts
        }

        val builder = BatchSqlBuilder(
            sqlClient,
            batch.entities().size < 2 || ctx.options.isBatchForbidden || forceOneByOne
        )
        val upsertContext = UpsertContextImpl(
            builder,
            tableType,
            if (batch.shape().idGetters.isEmpty()) batch.shape().type.idProp else null,
            sequenceIdGenerator,
            insertedGetters,
            discriminatorProp,
            updateDiscriminator,
            discriminatorGuardProp,
            nullGetters,
            conflictGetters,
            conflictPredicate,
            assignments,
            ignoreUpdate,
            updateWherePredicate,
            optimisticLockPredicate,
            versionGetter,
            forceMatchedUpdate || updateWherePredicate != null
        )
        sqlClient.dialect.upsert(upsertContext)
        val rowCounts = executeAndGetRowCounts(
            builder,
            batch.shape(),
            batch.entities(),
            true,
            ignoreUpdate,
            forceOneByOne
        )
        unloadCustomAssignmentTargets(batch.entities(), rowCounts, assignments)
        if (!ignoreUpdate) {
            unloadUnchangedVersion(batch.entities(), updatedGetters)
        } else if (resolveIdByKey) {
            // DO NOTHING reports only inserts as accepted, so their inserted version is known without a lookup.
            for (getter in defaultGetters) {
                if (getter.prop().isVersion) {
                    var index = 0
                    for (item in batch.entities().items()) {
                        if (rowCounts[index++] != 0) {
                            for (draft in item.getOriginalEntities()) {
                                draft.__set(getter.prop().id, getter.metadata().defaultValue)
                            }
                        }
                    }
                }
            }
        }
        if (resolveIdByKey && !ignoreUpdate) {
            val acceptedBatch =
                if (updateWherePredicate != null || optimisticLockPredicate != null ||
                    versionGetter != null || discriminatorGuardProp != null
                ) {
                    batchOf(batch, batch.shape(), acceptedOriginalEntities(batch, rowCounts))
                } else {
                    batch
                }
            if (acceptedBatch.entities().isNotEmpty()) {
                fillIdsAndGetRowCounts(
                    QueryReason.EXPLICIT_CONFLICT_TARGET,
                    null,
                    acceptedBatch,
                    SaveResultMaterializer.keyLookupProps(ctx, acceptedBatch)
                )
            }
        }
        if (userGeneratedIds && (ignoreUpdate || updateWherePredicate != null || optimisticLockPredicate != null ||
                versionGetter != null || discriminatorGuardProp != null)
        ) {
            unloadRejectedGeneratedIds(batch, rowCounts)
        }
        AffectedRows.add(ctx.affectedRowCountMap, tableType, rowCount(rowCounts))
        return rowCounts
    }

    private fun unloadRejectedGeneratedIds(batch: Batch<DraftSpi>, rowCounts: IntArray) {
        val idPropId = batch.shape().type.idProp!!.id
        var index = 0
        for (item in batch.entities().items()) {
            if (rowCounts[index++] == 0) {
                for (draft in item.getOriginalEntities()) {
                    draft.__unload(idPropId)
                }
            }
        }
    }

    private fun unchangedVersionProp(updatedGetters: List<PropertyGetter>): ImmutableProp? {
        if (ctx.options.versionMode != VersionMode.ASSIGNMENT) {
            return null
        }
        val versionProp = ctx.path.type.versionProp ?: return null
        for (getter in updatedGetters) {
            if (getter.prop().toOriginal() === versionProp.toOriginal()) {
                return null
            }
        }
        return versionProp
    }

    private fun restoreUnchangedVersion(
        draft: DraftSpi,
        oldRow: ImmutableSpi?,
        versionProp: ImmutableProp?
    ) {
        if (versionProp != null && oldRow != null && oldRow.__isLoaded(versionProp.id)) {
            draft.__set(versionProp.id, oldRow.__get(versionProp.id))
        }
    }

    private fun unloadUnchangedVersion(
        entities: EntityCollection<DraftSpi>,
        updatedGetters: List<PropertyGetter>
    ) {
        val versionProp = unchangedVersionProp(updatedGetters) ?: return
        val versionPropId = versionProp.id
        for (draft in entities) {
            draft.__unload(versionPropId)
        }
    }

    private fun unloadCustomAssignmentTargets(
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray,
        assignments: List<SaveAssignment>
    ) {
        val propIds = ArrayList<PropId>()
        for (assignment in assignments) {
            if (assignment.value != null) {
                val propId = assignment.target.prop().id
                if (!propIds.contains(propId)) {
                    propIds.add(propId)
                }
            }
        }
        if (propIds.isEmpty()) {
            return
        }
        var index = 0
        for (draft in entities) {
            if (rowCounts[index++] != 0) {
                for (propId in propIds) {
                    draft.__unload(propId)
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun materializeCustomAssignmentTargets(
        entityType: ImmutableType,
        entities: EntityCollection<DraftSpi>,
        rowCounts: IntArray,
        assignments: List<SaveAssignment>
    ) {
        val props = ArrayList<ImmutableProp>()
        for (assignment in assignments) {
            if (assignment.value != null && !props.contains(assignment.target.prop())) {
                props.add(assignment.target.prop())
            }
        }
        if (props.isEmpty()) {
            return
        }
        var fetcher: Fetcher<Any> = FetcherImpl<Any>(entityType.javaClass as Class<Any>)
        for (prop in props) {
            fetcher = fetcher.add(prop.name)
        }
        val idPropId = entityType.idProp!!.id
        val ids = ArrayList<Any?>()
        val acceptedDrafts = ArrayList<DraftSpi>()
        var index = 0
        for (draft in entities) {
            if (rowCounts[index++] != 0) {
                ids.add(draft.__get(idPropId))
                acceptedDrafts.add(draft)
            }
        }
        if (ids.isEmpty()) {
            return
        }
        val sqlClient: JSqlClient = ctx.options.sqlClient.caches { it.disableAll() }
        val fetchedMap: Map<Any?, Any> = (sqlClient.entities as EntitiesImpl)
            .forSaveCommandFetch(QueryReason.TRIGGER)
            .forConnection(ctx.con)
            .findMapByIds(fetcher, ids)
        for (draft in acceptedDrafts) {
            val fetched = fetchedMap[draft.__get(idPropId)] as ImmutableSpi?
            if (fetched != null) {
                for (prop in props) {
                    val propId = prop.id
                    if (fetched.__isLoaded(propId)) {
                        draft.__set(propId, fetched.__get(propId))
                    }
                }
            }
        }
    }

    private fun redundantSingleTableGetters(
        inheritanceInfo: InheritanceInfo?,
        targetType: ImmutableType
    ): List<PropertyGetter> {
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.SINGLE_TABLE) {
            return java.util.Collections.emptyList()
        }
        val rootType = inheritanceInfo.rootType
        val redundantGetters = ArrayList<PropertyGetter>()
        collectRedundantSingleTableGetters(redundantGetters, rootType, targetType)
        for (derivedType in rootType.allDerivedTypes) {
            collectRedundantSingleTableGetters(redundantGetters, derivedType, targetType)
        }
        return redundantGetters
    }

    private fun collectRedundantSingleTableGetters(
        getters: MutableList<PropertyGetter>,
        declaringType: ImmutableType,
        targetType: ImmutableType
    ) {
        if (declaringType.isAssignableFrom(targetType)) {
            return
        }
        for (prop in declaringType.declaredProps.values) {
            if (prop.isId || prop.isVersion || !prop.isColumnDefinition || prop.isDiscriminator) {
                continue
            }
            getters.addAll(PropertyGetter.propertyGetters(ctx.options.sqlClient, prop))
        }
    }

    private fun deleteRedundantJoinedRows(
        batch: Batch<DraftSpi>,
        inheritanceInfo: InheritanceInfo,
        typeChangeRows: TypeChangeRows?
    ) {
        if (typeChangeRows == null || typeChangeRows.oldTypeIdMap.isEmpty()) {
            return
        }
        val rootType = inheritanceInfo.rootType
        val targetType = batch.shape().type
        val retainedTypes = HashSet(joinedTableTypes(rootType, targetType))
        val strategy = ctx.options.sqlClient.metadataStrategy
        val tableIdMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
        for (e in typeChangeRows.oldTypeIdMap.entries) {
            for (tableType in joinedTableTypes(rootType, e.key)) {
                if (!retainedTypes.contains(tableType)) {
                    tableIdMap
                        .computeIfAbsent(tableType) { LinkedHashSet() }
                        .addAll(e.value)
                }
            }
        }
        if (tableIdMap.isEmpty()) {
            return
        }
        val tableTypes = ArrayList(tableIdMap.keys)
        tableTypes.sortWith { a, b -> compareJoinedCleanupTableTypes(strategy, a, b) }
        for (tableType in tableTypes) {
            val ids = tableIdMap[tableType]!!
            val builder = BatchSqlBuilder(
                ctx.options.sqlClient,
                ids.size < 2 || ctx.options.isBatchForbidden
            )
            builder.sql("delete from ")
                .sql(tableType.getTableName(strategy))
                .sql(" where ")
                .sql(rootType.idProp!!.getStorage<SingleColumn>(strategy)!!.name)
                .sql(" = ")
                .variable { id -> id }
            executeIdBatch(builder, ids)
        }
    }

    private fun validate(shape: Shape, insertOnly: Boolean) {
        validate(shape, insertOnly, java.util.Collections.emptySet())
    }

    private fun validate(
        shape: Shape,
        insertOnly: Boolean,
        implicitKeyProps: Collection<ImmutableProp>
    ) {
        // An explicit id conflict does not use partially supplied natural keys.
        val keyProps: Set<ImmutableProp> =
            if (ctx.options.isExactConflictTargetRequired(shape.type) &&
                !ctx.options.isKeyBasedConflict(shape.type) && shape.idGetters.isNotEmpty()
            ) {
                java.util.Collections.emptySet()
            } else {
                shape.keyProps(ctx.options.getKeyMatcher(shape.type), implicitKeyProps)
            }
        if (!insertOnly) {
            if (shape.isWild(keyProps)) {
                ctx.throwNeitherIdNorKey(shape.type, keyProps)
            }
        }
        val strategy = ctx.options.sqlClient.metadataStrategy
        if (shape.idGetters.isNotEmpty()) {
            val idProp = shape.type.idProp!!
            val definition = shape.type.idProp!!.getStorage<ColumnDefinition>(strategy)!!
            if (shape.idGetters.size < definition.size()) {
                ctx.throwIncompleteProperty(idProp, "id")
            }
        }
        val getterMap = shape.getterMap
        for (e in getterMap.entries) {
            val prop = e.key
            val getter = e.value
            if (prop.isReference(TargetLevel.ENTITY)) {
                val definition = prop.getStorage<ColumnDefinition>(strategy)!!
                if (getter.size < definition.size()) {
                    ctx.throwIncompleteProperty(prop, "associated id")
                }
            } else if (keyProps.contains(prop)) {
                val definition = prop.getStorage<ColumnDefinition>(strategy)!!
                if (getter.size < definition.size()) {
                    ctx.throwIncompleteProperty(prop, "key")
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun optimisticLockPredicate(): Predicate? {
        val optimisticLockCondition =
            ctx.options.getOptimisticLockCondition(ctx.path.type) as UpdateCondition<Any, Table<Any>>?
        if (optimisticLockCondition == null) {
            return null
        }
        val fakeQuery = MutableRootQueryImpl<Table<*>>(
            ctx.options.sqlClient,
            ctx.path.type,
            ExecutionPurpose.MUTATE,
            FilterLevel.DEFAULT
        )
        var table: Table<*> = fakeQuery.getTable<Table<*>>()
        if (table is TableImplementor<*>) {
            table = UntypedJoinDisabledTableProxy(
                table as TableImplementor<Any>,
                GENERAL_OPTIMISTIC_DISABLED_JOIN_REASON
            )
        } else {
            table = (table as TableProxy<Any>).__disableJoin<TableProxy<Any>>(
                GENERAL_OPTIMISTIC_DISABLED_JOIN_REASON
            )
        }
        val predicate = optimisticLockCondition.predicate(
            table as Table<Any>,
            ValueExpressionFactories.of<Any>()
        )
        if (predicate != null) {
            validateOptimisticLockCondition(predicate)
        }
        return predicate
    }

    private fun validateOptimisticLockCondition(predicate: Predicate) {
        val inheritanceInfo = ctx.path.type.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED) {
            return
        }
        val rootType = inheritanceInfo.rootType
        (predicate as Ast).accept(object : AstVisitor(AstContext(ctx.options.sqlClient)) {
            override fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
                this@Operator.validateRootOptimisticLockProp(rootType, prop)
            }

            override fun visitSaveInputValue(prop: ImmutableProp) {
                this@Operator.validateRootOptimisticLockProp(rootType, prop)
            }
        })
    }

    private fun validateRootOptimisticLockProp(rootType: ImmutableType, prop: ImmutableProp?) {
        if (prop == null) {
            return
        }
        val originalProp = prop.toOriginal()
        if (!originalProp.declaringType.isAssignableFrom(rootType)) {
            throw IllegalArgumentException(
                "User optimistic lock predicate for joined inheritance type \"" +
                    rootType +
                    "\" can only reference root-table properties, but \"" +
                    prop +
                    "\" is not declared by the inheritance root or its mapped superclasses"
            )
        }
    }

    private fun isChanged(props: Set<ImmutableProp>, oldRow: ImmutableSpi?, newRow: ImmutableSpi): Boolean {
        if (oldRow == null) {
            return true
        }
        var changed = false
        for (prop in props) {
            val propId = prop.id
            val isFrozenBackReference = ctx.backReferenceFrozen && prop === ctx.backReferenceProp
            if (!oldRow.__isLoaded(propId)) {
                if (isFrozenBackReference) {
                    ctx.throwUnloadedFrozenBackReference(ctx.backReferenceProp)
                }
                changed = true
            } else {
                val oldValue = oldRow.__get(propId)
                val newValue = newRow.__get(propId)
                if (isFrozenBackReference && oldValue != newValue) {
                    ctx.throwTargetIsNotTransferable(newRow)
                } else if (!changed && oldValue != newValue) {
                    changed = true
                }
            }
        }
        return changed
    }

    private fun executeAndGetRowCounts(
        builder: BatchSqlBuilder,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean
    ): IntArray {
        return executeAndGetRowCounts(builder, shape, entities, updatable, ignoreUpdate, false)
    }

    private fun executeAndGetRowCounts(
        builder: BatchSqlBuilder,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean,
        forceOneByOne: Boolean
    ): IntArray {
        if (entities.isEmpty()) {
            return EMPTY_ROW_COUNTS
        }
        if (forceOneByOne || entities.size < 2 || ctx.options.isBatchForbidden || isForcedOneByOne(shape, entities)) {
            return executeAndGetRowCountsOneByOne(builder, shape, entities, updatable, ignoreUpdate)
        }
        return executeAndGetRowCountsByBatch(builder, shape, entities, updatable, ignoreUpdate)
    }

    private fun isForcedOneByOne(
        shape: Shape,
        entities: EntityCollection<DraftSpi>
    ): Boolean {
        if (!ctx.options.sqlClient.dialect.isBatchDumb()) {
            return false
        }
        val deepestProp = ctx.path.prop
        if (deepestProp != null) {
            if (ctx.options.getAssociatedMode(deepestProp) == AssociatedSaveMode.REPLACE) {
                return true
            }
            if (deepestProp.isColumnDefinition) {
                return true
            }
        }
        val postAssociationPropIds = ArrayList<PropId>()
        for (prop in shape.type.props.values) {
            if (!prop.isColumnDefinition && prop.isAssociation(TargetLevel.ENTITY)) {
                postAssociationPropIds.add(prop.id)
            }
        }
        if (postAssociationPropIds.isEmpty()) {
            return false
        }
        val idPropId = shape.type.idProp!!.id
        val itr = entities.items().iterator()
        while (itr.hasNext()) {
            val item = itr.next()
            if (item.getEntity().__isLoaded(idPropId)) {
                continue
            }
            for (originalEntity in item.getOriginalEntities()) {
                for (postAssociationPropId in postAssociationPropIds) {
                    if (originalEntity.__isLoaded(postAssociationPropId)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun executeAndGetRowCountsOneByOne(
        builder: BatchSqlBuilder,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean
    ): IntArray {
        val sqlClient = builder.sqlClient()
        val tuple = builder.build()
        val executor = sqlClient.executor
        val sql = tuple._1
        val mapper = tuple._2
        val rowCounts = IntArray(entities.size)
        var rowIndex = 0
        val autoIdProp = if (shape.idGetters.isEmpty()) shape.type.idProp else null
        val autoIdReader = if (autoIdProp != null) sqlClient.getReader(autoIdProp) else null

        for (item in entities.items()) {
            val variables = mapper.variables(item.getEntity())
            rowCounts[rowIndex++] = executor.execute(
                Executor.Args(
                    sqlClient,
                    ctx.con,
                    sql,
                    variables,
                    tuple._3,
                    ExecutionPurpose.MUTATE,
                    ctx.options.exceptionTranslator,
                    StatementFactory { con, sqlText ->
                        if (shape.idGetters.isEmpty()) {
                            con.prepareStatement(sqlText, Statement.RETURN_GENERATED_KEYS)
                        } else {
                            con.prepareStatement(sqlText)
                        }
                    },
                    SqlFunction<PreparedStatement, Int> { stmt, args ->
                        var rowCount = 0
                        try {
                            val savepoint = if (ctx.options.isConstraintViolationTranslatable) {
                                SavepointManager.setIfNeeded(ctx.con, sqlClient)
                            } else {
                                null
                            }
                            try {
                                rowCount = stmt.executeUpdate()
                            } catch (ex: SQLException) {
                                SavepointManager.rollback({ stmt.connection }, savepoint)
                                throw ex
                            } finally {
                                SavepointManager.release({ stmt.connection }, savepoint)
                            }
                        } catch (ex: SQLException) {
                            val translateException = translateException(ex, args, shape, item.getEntity(), updatable)
                            if (translateException is RuntimeException) {
                                throw translateException
                            }
                            throw ExecutionException("Cannot execute the DML statement", translateException)
                        }
                        var id: Any? = null
                        if (autoIdReader != null) {
                            val rs = stmt.generatedKeys
                            try {
                                if (rs.next()) {
                                    id = autoIdReader.read(rs, Reader.Context(null, sqlClient))
                                }
                            } finally {
                                rs.close()
                            }
                        }
                        modifyEntity(
                            id,
                            shape,
                            item,
                            updatable,
                            ignoreUpdate,
                            rowCount
                        )
                        rowCount
                    }
                )
            )
        }
        return rowCounts
    }

    private fun executeAndGetRowCountsByBatch(
        builder: BatchSqlBuilder,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean
    ): IntArray {
        val sqlClient = ctx.options.sqlClient
        val tuple = builder.build()
        val batchContext = sqlClient.executor.executeBatch(
            ctx.con,
            tuple._1,
            if (shape.idGetters.isEmpty()) ctx.path.type.idProp else null,
            ExecutionPurpose.command(QueryReason.NONE),
            sqlClient,
            ctx.options.isConstraintViolationTranslatable
        )
        try {
            val mapper = tuple._2
            for (draft in entities) {
                batchContext.add(mapper.variables(draft) as List<Any>)
            }
            val rowCounts = batchContext.execute { ex, args ->
                val ctx = args as Executor.BatchContext
                if (ex is BatchUpdateException) {
                    modifyEntities(
                        ctx.generatedIds(),
                        shape,
                        entities,
                        updatable,
                        ignoreUpdate,
                        ex.updateCounts
                    )
                }
                translateException(ex, ctx, shape, entities, updatable) ?: ex
            }
            if (sqlClient.dialect.isBatchDumb()) {
                modifyEntities(null, shape, entities, updatable, ignoreUpdate, rowCounts)
            } else {
                modifyEntities(batchContext.generatedIds(), shape, entities, updatable, ignoreUpdate, rowCounts)
            }
            return rowCounts
        } finally {
            batchContext.close()
        }
    }

    private fun modifyEntity(
        generatedId: Any?,
        shape: Shape,
        item: EntityCollection.Item<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean,
        rowCount: Int
    ) {
        if (generatedId != null) {
            val idPropId = ctx.path.type.idProp!!.id
            for (draft in item.getOriginalEntities()) {
                draft.__set(idPropId, generatedId)
            }
        }

        val versionGetter = optimisticLockVersionGetter(shape)
        if (updatable && versionGetter != null) {
            val versionPropId = versionGetter.prop().id
            val version = item.getEntity().__get(versionPropId) as Int
            if (rowCount > 0) {
                for (draft in item.getOriginalEntities()) {
                    draft.__set(versionPropId, version + 1)
                }
            }
        } else if (ignoreUpdate) {
            val unloadedPropIds = ArrayList<PropId>()
            for (prop in ctx.path.type.props.values) {
                if (!prop.isMiddleTableDefinition && prop.isAssociation(TargetLevel.PERSISTENT)) {
                    unloadedPropIds.add(prop.id)
                }
            }
            if (unloadedPropIds.isEmpty()) {
                return
            }
            if (rowCount <= 0) {
                for (unloadedPropId in unloadedPropIds) {
                    for (draft in item.getOriginalEntities()) {
                        draft.__unload(unloadedPropId)
                    }
                }
            }
        }
    }

    private fun modifyEntities(
        generatedIds: Array<Any?>?,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean,
        rowCounts: IntArray
    ) {
        var generateIdIndex = 0
        var rowIndex = 0
        for (item in entities.items()) {
            modifyEntity(
                if (generatedIds != null && generatedIds.isNotEmpty() && rowCounts[rowIndex] > 0) {
                    generatedIds[generateIdIndex++]
                } else {
                    null
                },
                shape,
                item,
                updatable,
                ignoreUpdate,
                if (rowIndex < rowCounts.size) rowCounts[rowIndex] else -1
            )
            rowIndex++
        }
    }

    private fun execute(
        builder: BatchSqlBuilder,
        batch: Batch<DraftSpi>,
        updatable: Boolean,
        ignoreUpdate: Boolean
    ): Int {
        val rowCounts = executeAndGetRowCounts(
            builder,
            batch.shape(),
            batch.entities(),
            updatable,
            ignoreUpdate
        )
        return rowCount(rowCounts)
    }

    private fun executeIdBatch(builder: BatchSqlBuilder, ids: Collection<Any?>): Int {
        if (ids.isEmpty()) {
            return 0
        }
        val sqlClient = builder.sqlClient()
        val tuple = builder.build()
        val sql = tuple._1
        val mapper = tuple._2
        if (ids.size < 2 || ctx.options.isBatchForbidden) {
            var rowCount = 0
            for (id in ids) {
                rowCount += sqlClient.executor.execute(
                    Executor.Args(
                        sqlClient,
                        ctx.con,
                        sql,
                        mapper.variables(id),
                        tuple._3,
                        ExecutionPurpose.MUTATE,
                        ctx.options.exceptionTranslator,
                        null,
                        SqlFunction<PreparedStatement, Int> { stmt, _ -> stmt.executeUpdate() }
                    )
                )
            }
            return rowCount
        }
        val batchContext = sqlClient.executor.executeBatch(
            ctx.con,
            sql,
            null,
            ExecutionPurpose.command(QueryReason.NONE),
            sqlClient,
            ctx.options.isConstraintViolationTranslatable
        )
        try {
            for (id in ids) {
                batchContext.add(mapper.variables(id) as List<Any>)
            }
            return rowCount(batchContext.execute { ex, args -> convertFinalException(ex, args) ?: ex })
        } finally {
            batchContext.close()
        }
    }

    private fun translateException(
        ex: SQLException,
        args: Executor.Args<*>,
        shape: Shape,
        entity: DraftSpi,
        updatable: Boolean
    ): Exception? {
        if (!ctx.options.isConstraintViolationTranslatable) {
            return convertFinalException(ex, args)
        }
        val state = ex.sqlState
        if (state == null || !state.startsWith("23")) {
            return convertFinalException(ex, args)
        }
        val investigator = EntityInvestigator(
            SIMPLE_ILLEGAL_ROW_COUNTS,
            this.ctx.investigator(ctx.options.sqlClient),
            shape,
            java.util.Collections.singletonList(entity),
            updatable
        )
        var investigateEx = investigator.investigate()
        if (investigateEx == null) {
            investigateEx = ex
        }
        return convertFinalException(investigateEx, args)
    }

    private fun translateException(
        ex: SQLException,
        ctx: Executor.BatchContext?,
        shape: Shape,
        entities: Collection<DraftSpi>,
        updatable: Boolean
    ): Exception? {
        if (!this.ctx.options.isConstraintViolationTranslatable) {
            return convertFinalException(ex, ctx)
        }
        val state = ex.sqlState
        if (state == null || !state.startsWith("23") || ex !is BatchUpdateException) {
            return convertFinalException(ex, ctx)
        }
        val bue = ex
        val investigator = EntityInvestigator(
            bue.updateCounts,
            this.ctx.investigator(ctx!!),
            shape,
            entities,
            updatable
        )
        var investigateEx = investigator.investigate()
        if (investigateEx == null) {
            investigateEx = bue
        }
        return convertFinalException(investigateEx, ctx)
    }

    private fun convertFinalException(ex: Exception, args: ExceptionTranslator.Args?): Exception? {
        val translator: ExceptionTranslator<Exception>? = this.ctx.options.exceptionTranslator
        if (translator == null) {
            return ex
        }
        return translator.translate(ex, args)
    }

    private inner class UpdateContextImpl(
        private val builder: BatchSqlBuilder,
        private val tableType: ImmutableType,
        private val shape: Shape,
        private val idGetter: PropertyGetter,
        private val keyProps: Set<ImmutableProp>?,
        private val assignments: List<SaveAssignment>,
        discriminatorProp: ImmutableProp?,
        discriminatorGuardProp: ImmutableProp?,
        private val discriminatorGuardValue: Any?,
        private val nullGetters: List<PropertyGetter>,
        private val updateWherePredicate: Predicate?,
        private val optimisticLockPredicate: Predicate?,
        private val versionGetter: PropertyGetter?,
        private val fakeUpdate: Boolean
    ) : Dialect.UpdateContext {

        private val fakeUpdateGetter: PropertyGetter = Operator.fakeUpdateGetter(ctx.options.sqlClient, tableType)

        private val discriminatorGetter: PropertyGetter? =
            if (discriminatorProp != null) {
                PropertyGetter.propertyGetters(ctx.options.sqlClient, discriminatorProp)[0]
            } else {
                null
            }

        private val discriminatorGuardGetter: PropertyGetter? =
            if (discriminatorGuardProp != null) {
                val prop = shape
                    .type
                    .inheritanceInfo!!
                    .getDiscriminatorProp(shape.type)
                PropertyGetter
                    .propertyGetters(ctx.options.sqlClient, prop)[0]
            } else {
                null
            }

        override fun isIdInteger(): Boolean {
            return Classes.INT_TYPES.contains(
                shape.type.idProp!!.returnClass
            )
        }

        override fun isUpdatedByKey(): Boolean {
            return shape.idGetters.isEmpty()
        }

        override fun hasUpdatedColumns(): Boolean {
            return discriminatorGetter != null || nullGetters.isNotEmpty() || assignments.isNotEmpty()
        }

        override fun isFakeUpdateRequired(): Boolean {
            return fakeUpdate
        }

        override fun sql(sql: String): Dialect.UpdateContext {
            builder.sql(sql)
            return this
        }

        override fun sql(getter: ValueGetter): Dialect.UpdateContext {
            builder.sql(getter)
            return this
        }

        override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.UpdateContext {
            builder.enter(type)
            return this
        }

        override fun separator(): Dialect.UpdateContext {
            builder.separator()
            return this
        }

        override fun leave(): Dialect.UpdateContext {
            builder.leave()
            return this
        }

        override fun appendTableName(): Dialect.UpdateContext {
            val strategy = ctx.options.sqlClient.metadataStrategy
            builder.sql(tableType.getTableName(strategy))
            return this
        }

        override fun appendAssignments(): Dialect.UpdateContext {
            var hasAssignment = false
            if (discriminatorGetter != null) {
                builder.separator()
                    .sql(discriminatorGetter)
                    .sql(" = ")
                    .variable(discriminatorGetter)
                hasAssignment = true
            }
            for (getter in nullGetters) {
                builder.separator()
                    .sql(getter)
                    .sql(" = null")
                hasAssignment = true
            }
            for (assignment in assignments) {
                val getter = assignment.target
                if (getter != versionGetter) {
                    builder.separator()
                        .sql(getter)
                        .sql(" = ")
                    Operator.renderAssignmentValue(builder, assignment, "", "", null, "")
                    hasAssignment = true
                }
            }

            var actualVersionGetter = versionGetter
            if (actualVersionGetter == null) {
                val versionProp = ctx.path.type.versionProp
                if (ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK &&
                    versionProp != null &&
                    ctx.options.getUnloadedVersionBehavior(ctx.path.type) == UnloadedVersionBehavior.INCREASE
                ) {
                    actualVersionGetter = PropertyGetter
                        .propertyGetters(ctx.options.sqlClient, versionProp)[0]
                }
            }
            if (actualVersionGetter != null) {
                builder.separator()
                    .sql(actualVersionGetter)
                    .sql(" = ")
                    .sql(actualVersionGetter)
                    .sql(" + 1")
                hasAssignment = true
            }
            if (!hasAssignment && fakeUpdate) {
                builder.separator()
                    .sql(Dialect.FAKE_UPDATE_COMMENT)
                    .sql(" ")
                    .sql(fakeUpdateGetter)
                    .sql(" = ")
                    .sql(fakeUpdateGetter)
            }
            return this
        }

        override fun appendPredicates(): Dialect.UpdateContext {
            if (keyProps != null) {
                val getterMap = shape.getterMap
                for (keyProp in MutationKeys.matchingKeyProps(shape.type, keyProps)) {
                    var getters = getterMap[keyProp]
                    if (getters == null) {
                        getters = PropertyGetter.propertyGetters(ctx.options.sqlClient, keyProp)
                    }
                    for (getter in getters) {
                        builder.separator()
                            .sql(getter)
                            .sql(" = ")
                            .variable(getter)
                    }
                }
                val logicalDeletedInfo = shape.type.logicalDeletedInfo
                if (logicalDeletedInfo != null) {
                    builder.separator().logicalDeleteFilter(logicalDeletedInfo, null)
                }
            } else {
                for (getter in shape.idGetters) {
                    builder.separator()
                        .sql(getter)
                        .sql(" = ")
                        .variable(getter)
                }
            }
            if (versionGetter != null) {
                builder.separator()
                    .sql(versionGetter)
                    .sql(" = ")
                    .variable(versionGetter)
            }
            if (updateWherePredicate != null) {
                builder.separator()
                AbstractExpression.renderChild(
                    updateWherePredicate as Ast,
                    ExpressionPrecedences.AND,
                    builder
                )
            }
            if (optimisticLockPredicate != null) {
                builder.separator()
                AbstractExpression.renderChild(
                    optimisticLockPredicate as Ast,
                    ExpressionPrecedences.AND,
                    builder
                )
            }
            if (discriminatorGuardGetter != null &&
                (keyProps == null || !keyProps.contains(discriminatorGuardGetter.prop()))
            ) {
                builder.separator()
                    .sql(discriminatorGuardGetter)
                    .sql(" = ")
                if (discriminatorGuardValue != null) {
                    builder.variable { discriminatorGuardValue }
                } else {
                    builder.variable(discriminatorGuardGetter)
                }
            }
            return this
        }

        override fun appendId(): Dialect.UpdateContext {
            builder.sql(idGetter)
            return this
        }
    }

    private inner class UpsertContextImpl(
        private val builder: BatchSqlBuilder,
        private val tableType: ImmutableType,
        generatedIdProp: ImmutableProp?,
        private val sequenceIdGenerator: SequenceIdGenerator?,
        private val insertedGetters: List<PropertyGetter>,
        discriminatorProp: ImmutableProp?,
        private val updateDiscriminator: Boolean,
        discriminatorGuardProp: ImmutableProp?,
        private val nullGetters: List<PropertyGetter>,
        private val conflictGetters: List<PropertyGetter>,
        private val conflictPredicate: LogicalDeletedInfo?,
        private val assignments: List<SaveAssignment>,
        private val updateIgnored: Boolean,
        private val updateWherePredicate: Predicate?,
        private val optimisticLockPredicate: Predicate?,
        private val versionGetter: PropertyGetter?,
        private val fakeUpdate: Boolean
    ) : Dialect.UpsertContext {

        private val generatedIdGetter: PropertyGetter?

        private val fakeUpdateGetter: PropertyGetter

        private val discriminatorGetter: PropertyGetter?

        private val discriminatorGuardGetter: PropertyGetter?

        private var complete: Boolean? = null

        init {
            if (generatedIdProp != null && generatedIdProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                throw IllegalArgumentException("Generated id prop cannot be embeddable")
            }
            if (generatedIdProp != null &&
                (optimisticLockPredicate != null || versionGetter != null)
            ) {
                throw IllegalArgumentException(
                    "Optimistic lock is not support by upsert statement which can generate id"
                )
            }
            generatedIdGetter = if (generatedIdProp != null) {
                Shape.fullOf(builder.sqlClient(), tableType.javaClass)
                    .idGetters[0]
            } else {
                null
            }
            fakeUpdateGetter = Operator.fakeUpdateGetter(ctx.options.sqlClient, tableType)
            discriminatorGetter = if (discriminatorProp != null) {
                PropertyGetter.propertyGetters(ctx.options.sqlClient, discriminatorProp)[0]
            } else {
                null
            }
            discriminatorGuardGetter = if (discriminatorGuardProp != null) {
                PropertyGetter.propertyGetters(ctx.options.sqlClient, discriminatorGuardProp)[0]
            } else {
                null
            }
        }

        override fun hasUpdatedColumns(): Boolean {
            return !updateIgnored &&
                (assignments.isNotEmpty() ||
                    (updateDiscriminator && discriminatorGetter != null) ||
                    nullGetters.isNotEmpty())
        }

        override fun hasUpdateCondition(): Boolean {
            return optimisticLockPredicate != null ||
                updateWherePredicate != null ||
                versionGetter != null ||
                discriminatorGuardGetter != null
        }

        override fun hasGeneratedId(): Boolean {
            return generatedIdGetter != null
        }

        override fun isFakeUpdateRequired(): Boolean {
            return fakeUpdate
        }

        override fun isUpdateIgnored(): Boolean {
            return updateIgnored
        }

        override fun isComplete(): Boolean {
            var complete = this.complete
            if (complete == null) {
                complete = isComplete0()
                this.complete = complete
            }
            return complete
        }

        private fun isComplete0(): Boolean {
            for (assignment in assignments) {
                if (assignment.value != null) {
                    return false
                }
            }
            if (discriminatorGetter != null && !updateDiscriminator) {
                return false
            }
            for (getter in insertedGetters) {
                if (!conflictGetters.contains(getter) && !containsAssignmentTarget(getter)) {
                    return false
                }
            }
            if (assignments.isEmpty()) {
                return false
            }
            for (assignment in assignments) {
                if (!insertedGetters.contains(assignment.target)) {
                    return false
                }
            }
            return true
        }

        private fun containsAssignmentTarget(getter: PropertyGetter): Boolean {
            for (assignment in assignments) {
                if (assignment.target == getter) {
                    return true
                }
            }
            return false
        }

        override fun isIdInteger(): Boolean {
            if (generatedIdGetter == null) {
                return false
            }
            return Classes.INT_TYPES.contains(generatedIdGetter.prop().returnClass)
        }

        override fun hasConflictPredicate(): Boolean {
            return conflictPredicate != null
        }

        override fun getConflictGetters(): List<ValueGetter> {
            return java.util.Collections.unmodifiableList(conflictGetters)
        }

        override fun sql(sql: String): Dialect.UpsertContext {
            builder.sql(sql)
            return this
        }

        override fun sql(getter: ValueGetter): Dialect.UpsertContext {
            builder.sql(getter)
            return this
        }

        override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.UpsertContext {
            builder.enter(type)
            return this
        }

        override fun separator(): Dialect.UpsertContext {
            builder.separator()
            return this
        }

        override fun leave(): Dialect.UpsertContext {
            builder.leave()
            return this
        }

        private fun tableName(): String {
            return tableType.getTableName(ctx.options.sqlClient.metadataStrategy)
        }

        override fun appendTableName(): Dialect.UpsertContext {
            builder.sql(tableName())
            return this
        }

        override fun appendInsertedColumns(prefix: String): Dialect.UpsertContext {
            if (sequenceIdGenerator != null) {
                builder.separator()
                    .sql("(")
                    .sql(
                        builder.sqlClient()
                            .dialect
                            .getSelectIdFromSequenceSql(sequenceIdGenerator.sequenceName)
                    )
                    .sql(")")
            }
            for (getter in insertedGetters) {
                if (getter.prop().isId && sequenceIdGenerator == null) {
                    builder.separator().sql(prefix).sql(getter)
                }
            }
            if (discriminatorGetter != null) {
                builder.separator().sql(prefix).sql(discriminatorGetter)
            }
            for (getter in insertedGetters) {
                if (!getter.prop().isId) {
                    builder.separator().sql(prefix).sql(getter)
                }
            }
            for (getter in nullGetters) {
                builder.separator().sql(prefix).sql(getter)
            }
            return this
        }

        override fun appendConflictColumns(): Dialect.UpsertContext {
            for (getter in conflictGetters) {
                builder.separator().sql(getter)
            }
            return this
        }

        override fun appendConflictPredicate(alias: String?): Dialect.UpsertContext {
            if (conflictPredicate != null) {
                builder.logicalDeleteConflictPredicate(conflictPredicate, alias)
            }
            return this
        }

        override fun appendInsertingValues(): Dialect.UpsertContext {
            builder.enter(AbstractSqlBuilder.ScopeType.COMMA)
            for (getter in insertedGetters) {
                if (getter.prop().isId) {
                    builder.separator().variable(getter)
                }
            }
            if (discriminatorGetter != null) {
                builder.separator().variable(discriminatorGetter)
            }
            for (getter in insertedGetters) {
                if (!getter.prop().isId) {
                    builder.separator().variable(getter)
                }
            }
            for (ignored in nullGetters) {
                builder.separator().sql("null")
            }
            builder.leave()
            return this
        }

        override fun appendUpdatingAssignments(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): Dialect.UpsertContext {
            if (updateDiscriminator && discriminatorGetter != null) {
                builder.separator()
                    .sql(discriminatorGetter)
                    .sql(" = ")
                    .variable(discriminatorGetter)
            }
            for (getter in nullGetters) {
                builder.separator()
                    .sql(getter)
                    .sql(" = null")
            }
            for (assignment in assignments) {
                val getter = assignment.target
                builder.separator()
                    .sql(getter)
                    .sql(" = ")
                appendUpdatingValue(assignment, targetPrefix, targetSuffix, sourcePrefix, sourceSuffix)
            }
            return this
        }

        override fun appendFakeUpdateAssignment(targetPrefix: String, targetSuffix: String): Dialect.UpsertContext {
            builder.sql(Dialect.FAKE_UPDATE_COMMENT)
                .sql(" ")
                .sql(fakeUpdateGetter)
                .sql(" = ")
                .sql(targetPrefix)
                .sql(fakeUpdateGetter)
                .sql(targetSuffix)
            return this
        }

        override fun appendConditionalUpdatingAssignments(
            sourcePrefix: String,
            sourceSuffix: String,
            valuePrefix: String,
            valueSuffix: String
        ): Dialect.UpsertContext {
            if (updateDiscriminator && discriminatorGetter != null) {
                appendConditionalUpdatingAssignment(discriminatorGetter, true, sourcePrefix, sourceSuffix) {
                    builder.variable(discriminatorGetter)
                }
            }
            for (getter in nullGetters) {
                appendConditionalUpdatingAssignment(getter, true, sourcePrefix, sourceSuffix) {
                    builder.sql("null")
                }
            }
            for (assignment in assignments) {
                val getter = assignment.target
                appendConditionalUpdatingAssignment(getter, true, sourcePrefix, sourceSuffix) {
                    appendUpdatingValue(assignment, "", "", valuePrefix, valueSuffix)
                }
            }
            return this
        }

        override fun appendUpdateCondition(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): Dialect.UpsertContext {
            var hasPrevious = false
            if (updateWherePredicate != null) {
                builder.pushValueGetterRender(targetPrefix, targetSuffix)
                builder.pushSaveInputValueRender(sourcePrefix, sourceSuffix)
                try {
                    AbstractExpression.renderChild(
                        updateWherePredicate as Ast,
                        ExpressionPrecedences.AND,
                        builder
                    )
                } finally {
                    builder.popSaveInputValueRender()
                    builder.popValueGetterRender()
                }
                hasPrevious = true
            }
            if (optimisticLockPredicate != null) {
                if (hasPrevious) {
                    builder.sql(" and ")
                }
                builder.pushValueGetterRender(targetPrefix, targetSuffix)
                builder.pushSaveInputValueRender(sourcePrefix, sourceSuffix)
                try {
                    AbstractExpression.renderChild(
                        optimisticLockPredicate as Ast,
                        ExpressionPrecedences.AND,
                        builder
                    )
                } finally {
                    builder.popSaveInputValueRender()
                    builder.popValueGetterRender()
                }
                hasPrevious = true
            }
            if (versionGetter != null) {
                if (hasPrevious) {
                    builder.sql(" and ")
                }
                builder
                    .sql(targetPrefix)
                    .sql(versionGetter)
                    .sql(targetSuffix)
                    .sql(" = ")
                    .sql(sourcePrefix)
                    .sql(versionGetter)
                    .sql(sourceSuffix)
                hasPrevious = true
            }
            if (discriminatorGuardGetter != null) {
                if (hasPrevious) {
                    builder.sql(" and ")
                }
                builder
                    .sql(targetPrefix)
                    .sql(discriminatorGuardGetter)
                    .sql(targetSuffix)
                    .sql(" = ")
                    .sql(sourcePrefix)
                    .sql(discriminatorGuardGetter)
                    .sql(sourceSuffix)
            }
            return this
        }

        private fun appendConditionalUpdatingAssignment(
            getter: PropertyGetter,
            useIf: Boolean,
            sourcePrefix: String,
            sourceSuffix: String,
            valueAppender: () -> Unit
        ) {
            builder.separator()
                .sql(getter)
                .sql(" = ")
            if (useIf) {
                builder.sql("if(")
                appendUpdateCondition("", "", sourcePrefix, sourceSuffix)
                builder.sql(", ")
                valueAppender()
                builder.sql(", ").sql(getter).sql(")")
            } else {
                valueAppender()
            }
        }

        private fun appendUpdatingValue(
            assignment: SaveAssignment,
            targetPrefix: String,
            targetSuffix: String,
            inputPrefix: String,
            inputSuffix: String
        ) {
            val getter = assignment.target
            if (assignment.value == null &&
                getter.metadata().valueProp!!.isVersion &&
                ctx.options.versionMode == VersionMode.OPTIMISTIC_LOCK &&
                ctx.options.getOptimisticLockCondition(ctx.path.type) == null
            ) {
                builder.sql(inputPrefix)
                    .sql(getter)
                    .sql(inputSuffix)
                    .sql(" + 1")
            } else {
                Operator.renderAssignmentValue(
                    builder,
                    assignment,
                    targetPrefix,
                    targetSuffix,
                    if (assignment.value != null) null else inputPrefix,
                    inputSuffix
                )
            }
        }

        override fun appendGeneratedId(): Dialect.UpsertContext {
            if (generatedIdGetter != null) {
                builder.sql(generatedIdGetter)
            }
            return this
        }

        override fun appendId(): Dialect.UpsertContext {
            builder.sql(
                Shape.fullOf(builder.sqlClient(), tableType.javaClass)
                    .idGetters[0]
            )
            return this
        }
    }

    private class TypeChangeRows(
        val oldTypeIdMap: Map<ImmutableType, Set<Any?>>
    ) {

        fun ids(): Set<Any?> {
            val ids = LinkedHashSet<Any?>()
            for (typeIds in oldTypeIdMap.values) {
                ids.addAll(typeIds)
            }
            return ids
        }

        fun filteredBy(ids: Set<Any?>): TypeChangeRows {
            if (ids.isEmpty() || oldTypeIdMap.isEmpty()) {
                return EMPTY
            }
            val filteredMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
            for (e in oldTypeIdMap.entries) {
                val filteredIds = LinkedHashSet<Any?>()
                for (id in e.value) {
                    if (ids.contains(id)) {
                        filteredIds.add(id)
                    }
                }
                if (filteredIds.isNotEmpty()) {
                    filteredMap[e.key] = filteredIds
                }
            }
            return if (filteredMap.isEmpty()) EMPTY else TypeChangeRows(filteredMap)
        }

        companion object {
            val EMPTY = TypeChangeRows(java.util.Collections.emptyMap())
        }
    }

    class MutationRows private constructor(
        @JvmField val acceptedDrafts: EntityCollection<DraftSpi>?
    ) {

        companion object {
            @JvmField
            val UNKNOWN = MutationRows(null)

            @JvmField
            val EMPTY = MutationRows(EntityList())

            @JvmStatic
            fun accepted(acceptedDrafts: EntityCollection<DraftSpi>): MutationRows {
                return if (acceptedDrafts.isEmpty()) EMPTY else MutationRows(acceptedDrafts)
            }
        }
    }
}

