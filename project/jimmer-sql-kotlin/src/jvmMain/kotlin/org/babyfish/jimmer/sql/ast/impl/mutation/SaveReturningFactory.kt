package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import java.util.Collections

object SaveReturningFactory {

    @JvmStatic
    fun forInsert(
        ctx: SaveContext,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        tableType: ImmutableType,
        sequenceIdGenerator: SequenceIdGenerator?,
        generatedId: Boolean,
        insertedGetters: List<PropertyGetter>,
        discriminatorGetter: PropertyGetter?,
        defaultGetters: List<PropertyGetter>
    ): SaveReturning? {
        val sqlClient = ctx.options.sqlClient
        if (!sqlClient.dialect.isInsertReturningSupported()) {
            return null
        }
        if (entities.size > 1 && generatedId && !sqlClient.dialect.isInsertBatchReturningByOrderSupported()) {
            return null
        }
        val basic = basicForInsert(ctx, shape) ?: return null
        val fetcherAnalysis = SaveFetcherAnalysis.of(basic.fetcher, tableType)
        val returningFetcherProps: List<ImmutableProp> =
            if (ctx.options.isSaveResultReadsAllProperties) {
                fetcherAnalysis.returningProps
            } else {
                Collections.emptyList()
            }
        if (returningFetcherProps.isEmpty() && fetcherAnalysis.databaseDefaultProps.isEmpty()) {
            return null
        }
        val idGetters = Shape.fullOf(sqlClient, tableType.javaClass).idGetters
        if (idGetters.size != 1 || !isSingleColumn(idGetters[0])) {
            return null
        }
        val idGetter = idGetters[0]
        val matchMode: SaveReturningMatchMode
        val matchGetters: List<PropertyGetter>
        if (generatedId) {
            matchMode = SaveReturningMatchMode.ORDER
            matchGetters = Collections.emptyList()
        } else {
            matchMode = SaveReturningMatchMode.ID
            matchGetters = Collections.singletonList(idGetter)
            if (hasDuplicateKeys(matchGetters, entities)) {
                return null
            }
        }
        val sourceValues = insertSourceValues(
            sqlClient,
            tableType,
            sequenceIdGenerator,
            insertedGetters,
            discriminatorGetter,
            defaultGetters
        )
        val returning = returningColumns(
            sqlClient,
            idGetter,
            insertReturningProps(
                shape.type,
                fetcherAnalysis.databaseDefaultProps,
                returningFetcherProps
            ),
            basic.logicalDeletedInfo,
            matchGetters
        ) ?: return null
        return SaveReturning(
            ctx,
            shape,
            tableType,
            SaveReturningKind.INSERT,
            matchMode,
            sourceValues,
            Collections.emptyList(),
            null,
            null,
            idGetter,
            matchGetters,
            returning.matchIndexes,
            returning.getters,
            returning.props,
            returning.logicalDeletedIndex,
            basic.logicalDeletedInfo,
            basic.logicalDeletedBehavior,
            null,
            null
        )
    }

    @JvmStatic
    fun forUpdate(
        ctx: SaveContext,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        assignments: List<SaveAssignment>,
        discriminatorProp: ImmutableProp?,
        discriminatorGuardProp: ImmutableProp?,
        discriminatorGuardValue: Any?,
        nullGetters: List<PropertyGetter>,
        updateCondition: SaveReturningUpdateCondition?,
        keyProps: Set<ImmutableProp>?,
        updateWherePredicate: Predicate?,
        optimisticLockPredicate: Predicate?,
        versionGetter: PropertyGetter?,
        fakeUpdate: Boolean,
        forceOneByOne: Boolean
    ): SaveReturning? {
        val sqlClient = ctx.options.sqlClient
        if (!sqlClient.dialect.isUpdateByValuesReturningSupported()) {
            return null
        }
        if (updateWherePredicate != null) {
            return null
        }
        val customTargetGetters = customTargetGetters(assignments)
        val requiredReturningGetters =
            requiredUpdateReturningGetters(customTargetGetters, versionGetter)
        val basic = basic(
            ctx,
            shape,
            entities,
            false,
            customTargetGetters,
            false,
            false
        ) ?: return null
        if (fakeUpdate ||
            forceOneByOne ||
            (assignments.isEmpty() &&
                discriminatorProp == null &&
                nullGetters.isEmpty() &&
                versionGetter == null)
        ) {
            return null
        }
        val fetcherAnalysis = SaveFetcherAnalysis.of(basic.fetcher, shape.type)
        val returningFetcherProps = unresolvedFetcherProps(
            fetcherAnalysis.returningProps,
            entities,
            if (ctx.options.isSaveResultReadsAllProperties) {
                Collections.emptyList()
            } else {
                defaultSourceGetters(assignments)
            }
        )
        if (returningFetcherProps.isEmpty() && versionGetter == null) {
            return null
        }
        val idGetters = Shape.fullOf(sqlClient, shape.type.javaClass).idGetters
        if (idGetters.size != 1 || !isSingleColumn(idGetters[0])) {
            return null
        }
        val idGetter = idGetters[0]
        var updateCondition0 = updateCondition
        val matchGetters: List<PropertyGetter>
        val matchMode: SaveReturningMatchMode
        if (keyProps != null) {
            matchMode = SaveReturningMatchMode.KEY
            val getters = propertyGetters(
                sqlClient,
                MutationKeys.matchingKeyProps(shape.type, keyProps)
            ) ?: return null
            matchGetters = getters
            val logicalDeletedInfo = basic.logicalDeletedInfo
            if (logicalDeletedInfo != null) {
                updateCondition0 = SaveReturningUpdateCondition.and(
                    updateCondition0,
                    SaveReturningUpdateCondition.logicalDeletedGuard(logicalDeletedInfo)
                )
            }
        } else {
            matchMode = SaveReturningMatchMode.ID
            matchGetters = Collections.singletonList(idGetter)
        }
        if (hasDuplicateKeys(matchGetters, entities)) {
            return null
        }
        val discriminatorGetter =
            if (discriminatorProp != null) {
                PropertyGetter.propertyGetters(sqlClient, discriminatorProp)[0]
            } else {
                null
            }
        if (discriminatorGetter != null && !isSingleColumn(discriminatorGetter)) {
            return null
        }
        for (getter in nullGetters) {
            if (!isSingleColumn(getter)) {
                return null
            }
        }
        val update = SaveReturningUpdate(
            discriminatorGetter,
            Collections.unmodifiableList(ArrayList(nullGetters)),
            assignments
        )
        val updatedGetters = defaultSourceGetters(assignments)
        val sourceValues = ArrayList<SaveReturningColumnValue>(
            assignments.size + matchGetters.size + 2
        )
        for (getter in matchGetters) {
            sourceValues.add(
                SaveReturningColumnValue(getter, SaveReturningValueMode.VALUE, null)
            )
        }
        if (versionGetter != null) {
            if (!isSingleColumn(versionGetter)) {
                return null
            }
            sourceValues.add(
                SaveReturningColumnValue(versionGetter, SaveReturningValueMode.VALUE, null)
            )
        }
        for (assignment in assignments) {
            val getter = assignment.target
            if (!isSingleColumn(getter)) {
                return null
            }
            if (assignment.value == null) {
                sourceValues.add(
                    SaveReturningColumnValue(getter, SaveReturningValueMode.VALUE, null)
                )
            } else {
                for (inputGetter in assignment.inputGetters) {
                    SaveReturningColumnValue.addIfAbsent(
                        sourceValues,
                        inputGetter,
                        SaveReturningValueMode.VALUE
                    )
                }
            }
        }
        if (discriminatorGetter != null) {
            SaveReturningColumnValue.addIfAbsent(
                sourceValues,
                discriminatorGetter,
                SaveReturningValueMode.VALUE
            )
        }
        if (updateCondition0 == null && discriminatorGuardProp != null) {
            updateCondition0 = SaveReturningUpdateCondition.discriminatorGuard(
                sqlClient,
                shape.type,
                discriminatorGuardValue
            )
        }
        if (optimisticLockPredicate != null) {
            val optimisticLockCondition =
                SaveReturningUpdateCondition.fromPredicate(
                    sqlClient,
                    optimisticLockPredicate
                ) ?: return null
            updateCondition0 = SaveReturningUpdateCondition.and(
                updateCondition0,
                optimisticLockCondition
            )
        }
        val uc = updateCondition0
        if (uc != null) {
            uc.addSourceValues(sourceValues)
        }
        val returning = returningColumns(
            sqlClient,
            idGetter,
            updateReturningProps(
                shape.type,
                requiredReturningGetters,
                returningFetcherProps
            ),
            basic.logicalDeletedInfo,
            matchGetters
        ) ?: return null
        return SaveReturning(
            ctx,
            shape,
            shape.type,
            SaveReturningKind.UPDATE,
            matchMode,
            Collections.unmodifiableList(sourceValues),
            Collections.unmodifiableList(ArrayList(updatedGetters)),
            updateCondition0,
            versionGetter,
            idGetter,
            matchGetters,
            returning.matchIndexes,
            returning.getters,
            returning.props,
            returning.logicalDeletedIndex,
            basic.logicalDeletedInfo,
            basic.logicalDeletedBehavior,
            update,
            null
        )
    }

    @JvmStatic
    fun forUpsert(
        ctx: SaveContext,
        batch: Batch<DraftSpi>,
        tableType: ImmutableType,
        generatedIdProp: ImmutableProp?,
        sequenceIdGenerator: SequenceIdGenerator?,
        insertedGetters: List<PropertyGetter>,
        discriminatorProp: ImmutableProp?,
        updateDiscriminator: Boolean,
        discriminatorGuardProp: ImmutableProp?,
        nullGetters: List<PropertyGetter>,
        conflictGetters: List<PropertyGetter>,
        conflictPredicate: LogicalDeletedInfo?,
        assignments: List<SaveAssignment>,
        ignoreUpdate: Boolean,
        updateWherePredicate: Predicate?,
        optimisticLockPredicate: Predicate?,
        versionGetter: PropertyGetter?,
        fakeUpdate: Boolean,
        forceOneByOne: Boolean
    ): SaveReturning? {
        val sqlClient = ctx.options.sqlClient
        if (!sqlClient.dialect.isUpsertSupported() ||
            !sqlClient.dialect.isUpsertReturningSupported()
        ) {
            return null
        }
        val requiredReturningGetters = customTargetGetters(assignments)
        val matchByKey = conflictGetters.none { it.prop().isId }
        val resolveIdByKey = matchByKey && batch.shape().idGetters.isNotEmpty()
        val basic = basic(
            ctx,
            batch.shape(),
            batch.entities(),
            generatedIdProp != null,
            requiredReturningGetters,
            updateWherePredicate != null,
            resolveIdByKey
        ) ?: return null
        if (versionGetter != null || forceOneByOne) {
            return null
        }
        val fetcherAnalysis = SaveFetcherAnalysis.of(basic.fetcher, tableType)
        var returningFetcherProps: List<ImmutableProp> = unresolvedFetcherProps(
            fetcherAnalysis.returningProps,
            batch.entities(),
            if (ctx.options.isSaveResultReadsAllProperties) {
                Collections.emptyList()
            } else {
                upsertKnownSourceGetters(insertedGetters, assignments, ignoreUpdate)
            }
        )
        if (returningFetcherProps.isEmpty() &&
            generatedIdProp == null &&
            updateWherePredicate == null &&
            !resolveIdByKey
        ) {
            return null
        }
        if (resolveIdByKey && tableType.versionProp != null) {
            val versionProp = tableType.versionProp!!
            val mutableProps = ArrayList(returningFetcherProps)
            addProp(mutableProps, versionProp)
            returningFetcherProps = mutableProps
        }
        if (generatedIdProp != null && generatedIdProp.isEmbedded(EmbeddedLevel.SCALAR)) {
            return null
        }
        val idGetter = Shape.fullOf(sqlClient, tableType.javaClass).idGetters[0]
        if (!isSingleColumn(idGetter)) {
            return null
        }
        val matchGetters: List<PropertyGetter>
        val matchMode: SaveReturningMatchMode
        if (matchByKey) {
            matchMode = SaveReturningMatchMode.KEY
            matchGetters = conflictGetters
        } else {
            matchMode = SaveReturningMatchMode.ID
            matchGetters = Collections.singletonList(idGetter)
        }
        if (matchGetters.isEmpty() || hasDuplicateKeys(matchGetters, batch.entities())) {
            return null
        }
        val discriminatorGetter =
            if (discriminatorProp != null) {
                PropertyGetter.propertyGetters(sqlClient, discriminatorProp)[0]
            } else {
                null
            }
        val upsert = SaveReturningUpsert(
            generatedIdProp,
            sequenceIdGenerator,
            discriminatorGetter,
            updateDiscriminator,
            if (discriminatorGuardProp != null) {
                PropertyGetter.propertyGetters(sqlClient, discriminatorGuardProp)[0]
            } else {
                null
            },
            Collections.unmodifiableList(ArrayList(nullGetters)),
            Collections.unmodifiableList(ArrayList(conflictGetters)),
            conflictPredicate,
            assignments,
            ignoreUpdate,
            // Returning existing fields needs a matched row even when its id is already supplied.
            fakeUpdate || resolveIdByKey || !returningFetcherProps.isEmpty()
        )
        val sourceValues = ArrayList<SaveReturningColumnValue>(
            upsertSourceValues(
                sqlClient,
                tableType,
                sequenceIdGenerator,
                insertedGetters,
                discriminatorGetter,
                nullGetters
            )
        )
        for (assignment in assignments) {
            if (assignment.value != null) {
                for (inputGetter in assignment.inputGetters) {
                    if (!SaveReturningColumnValue.contains(sourceValues, inputGetter)) {
                        return null
                    }
                }
            }
        }
        var updateCondition: SaveReturningUpdateCondition? = null
        if (updateWherePredicate != null) {
            if (!sqlClient.dialect.isUpsertWithUpdateWhereSupported()) {
                return null
            }
            val condition = SaveReturningUpdateCondition.fromPredicate(
                sqlClient,
                updateWherePredicate
            )
            if (condition == null || !condition.isSourceValueReady(sourceValues)) {
                return null
            }
            updateCondition = condition
        }
        if (optimisticLockPredicate != null) {
            if (!sqlClient.dialect.isUpsertWithOptimisticLockSupported()) {
                return null
            }
            val optimisticLockCondition = SaveReturningUpdateCondition.fromPredicate(
                sqlClient,
                optimisticLockPredicate
            )
            if (optimisticLockCondition == null ||
                !optimisticLockCondition.isSourceValueReady(sourceValues)
            ) {
                return null
            }
            updateCondition = SaveReturningUpdateCondition.and(
                updateCondition,
                optimisticLockCondition
            )
        }
        val returning = returningColumns(
            sqlClient,
            idGetter,
            updateReturningProps(
                batch.shape().type,
                requiredReturningGetters,
                returningFetcherProps
            ),
            basic.logicalDeletedInfo,
            matchGetters
        ) ?: return null
        return SaveReturning(
            ctx,
            batch.shape(),
            tableType,
            SaveReturningKind.UPSERT,
            matchMode,
            Collections.unmodifiableList(sourceValues),
            Collections.emptyList(),
            updateCondition,
            null,
            idGetter,
            Collections.unmodifiableList(ArrayList(matchGetters)),
            returning.matchIndexes,
            returning.getters,
            returning.props,
            returning.logicalDeletedIndex,
            basic.logicalDeletedInfo,
            basic.logicalDeletedBehavior,
            null,
            upsert
        )
    }

    private fun basic(
        ctx: SaveContext,
        shape: Shape,
        entities: EntityCollection<DraftSpi>,
        idWillBeLoadedByDml: Boolean,
        requiredReturningGetters: List<PropertyGetter>,
        acceptanceRequired: Boolean,
        keyIdRequired: Boolean
    ): SaveReturningBasic? {
        val resultRequired = acceptanceRequired || keyIdRequired
        if (!ctx.options.isSaveReturningEnabled && !resultRequired) {
            return null
        }
        val nested = ctx.path.parent != null
        if ((nested && !keyIdRequired) ||
            ctx.trigger != null ||
            (ctx.fetcher == null && !resultRequired)
        ) {
            return null
        }
        val sqlClient = ctx.options.sqlClient
        val logicalDeletedBehavior = sqlClient.filters.getBehavior(shape.type)
        val logicalDeletedInfo = logicalDeletedInfo(shape.type, logicalDeletedBehavior)
        // Cascades need the matched id for linking; fetching their other properties remains a separate concern.
        val fetcher: Fetcher<*> =
            if (!nested && ctx.fetcher != null) {
                ctx.fetcher!!
            } else {
                FetcherImpl(shape.type.javaClass)
            }
        if (!resultRequired &&
            !isFetchRequired(ctx, fetcher, entities, idWillBeLoadedByDml) &&
            !isReturningRequiredByFetcher(
                fetcher,
                shape.type,
                requiredReturningGetters
            )
        ) {
            return null
        }
        return SaveReturningBasic(fetcher, logicalDeletedInfo, logicalDeletedBehavior)
    }

    private fun basicForInsert(
        ctx: SaveContext,
        shape: Shape
    ): SaveReturningBasic? {
        if (!ctx.options.isSaveReturningEnabled) {
            return null
        }
        if (ctx.path.parent != null || ctx.trigger != null || ctx.fetcher == null) {
            return null
        }
        val sqlClient = ctx.options.sqlClient
        val fetcher = ctx.fetcher!!
        val logicalDeletedBehavior = sqlClient.filters.getBehavior(shape.type)
        val logicalDeletedInfo = logicalDeletedInfo(shape.type, logicalDeletedBehavior)
        return SaveReturningBasic(fetcher, logicalDeletedInfo, logicalDeletedBehavior)
    }

    private fun logicalDeletedInfo(
        type: ImmutableType,
        behavior: LogicalDeletedBehavior
    ): LogicalDeletedInfo? {
        val info = type.logicalDeletedInfo
        return if (info != null && behavior != LogicalDeletedBehavior.IGNORED) info else null
    }

    private fun insertSourceValues(
        sqlClient: JSqlClientImplementor,
        tableType: ImmutableType,
        sequenceIdGenerator: SequenceIdGenerator?,
        insertedGetters: List<PropertyGetter>,
        discriminatorGetter: PropertyGetter?,
        defaultGetters: List<PropertyGetter>
    ): List<SaveReturningColumnValue> {
        val sourceValues = ArrayList<SaveReturningColumnValue>()
        if (sequenceIdGenerator != null) {
            sourceValues.add(
                SaveReturningColumnValue(
                    Shape.fullOf(sqlClient, tableType.javaClass).idGetters[0],
                    SaveReturningValueMode.SEQUENCE,
                    sequenceIdGenerator
                )
            )
        }
        for (getter in insertedGetters) {
            sourceValues.add(
                SaveReturningColumnValue(getter, SaveReturningValueMode.VALUE, null)
            )
        }
        if (discriminatorGetter != null) {
            sourceValues.add(
                SaveReturningColumnValue(discriminatorGetter, SaveReturningValueMode.VALUE, null)
            )
        }
        for (getter in defaultGetters) {
            sourceValues.add(
                SaveReturningColumnValue(getter, SaveReturningValueMode.DEFAULT, null)
            )
        }
        return Collections.unmodifiableList(sourceValues)
    }

    private fun upsertSourceValues(
        sqlClient: JSqlClientImplementor,
        tableType: ImmutableType,
        sequenceIdGenerator: SequenceIdGenerator?,
        insertedGetters: List<PropertyGetter>,
        discriminatorGetter: PropertyGetter?,
        nullGetters: List<PropertyGetter>
    ): List<SaveReturningColumnValue> {
        val sourceValues = ArrayList<SaveReturningColumnValue>()
        if (sequenceIdGenerator != null) {
            sourceValues.add(
                SaveReturningColumnValue(
                    Shape.fullOf(sqlClient, tableType.javaClass).idGetters[0],
                    SaveReturningValueMode.SEQUENCE,
                    sequenceIdGenerator
                )
            )
        }
        for (getter in insertedGetters) {
            sourceValues.add(
                SaveReturningColumnValue(getter, SaveReturningValueMode.VALUE, null)
            )
        }
        if (discriminatorGetter != null) {
            sourceValues.add(
                SaveReturningColumnValue(discriminatorGetter, SaveReturningValueMode.VALUE, null)
            )
        }
        for (getter in nullGetters) {
            sourceValues.add(
                SaveReturningColumnValue(getter, SaveReturningValueMode.NULL, null)
            )
        }
        return Collections.unmodifiableList(sourceValues)
    }

    private fun updateReturningProps(
        type: ImmutableType,
        requiredGetters: List<PropertyGetter>,
        fetcherProps: List<ImmutableProp>
    ): MutableList<ImmutableProp>? {
        val props = ArrayList<ImmutableProp>()
        addProp(props, type.idProp)
        for (getter in requiredGetters) {
            addProp(props, getter.prop())
        }
        for (prop in fetcherProps) {
            if (!addScalarProp(props, prop)) {
                return null
            }
        }
        return props
    }

    private fun insertReturningProps(
        type: ImmutableType,
        databaseDefaultProps: List<ImmutableProp>,
        returningFetcherProps: List<ImmutableProp>
    ): MutableList<ImmutableProp>? {
        val props = ArrayList<ImmutableProp>()
        addProp(props, type.idProp)
        for (prop in returningFetcherProps) {
            if (!addScalarProp(props, prop)) {
                return null
            }
        }
        for (prop in databaseDefaultProps) {
            if (!addScalarProp(props, prop)) {
                return null
            }
        }
        return props
    }

    private fun unresolvedFetcherProps(
        fetcherProps: List<ImmutableProp>,
        entities: EntityCollection<DraftSpi>,
        knownSourceGetters: Collection<PropertyGetter>
    ): List<ImmutableProp> {
        if (fetcherProps.isEmpty() || knownSourceGetters.isEmpty()) {
            return fetcherProps
        }
        val props = ArrayList<ImmutableProp>(fetcherProps.size)
        for (prop in fetcherProps) {
            if (!isLoadedSourceProp(prop, entities, knownSourceGetters)) {
                props.add(prop)
            }
        }
        return props
    }

    private fun upsertKnownSourceGetters(
        insertedGetters: List<PropertyGetter>,
        assignments: List<SaveAssignment>,
        ignoreUpdate: Boolean
    ): List<PropertyGetter> {
        if (ignoreUpdate) {
            return insertedGetters
        }
        val getters = ArrayList<PropertyGetter>()
        for (insertedGetter in insertedGetters) {
            if (containsDefaultAssignmentTargetProp(assignments, insertedGetter.prop())) {
                getters.add(insertedGetter)
            }
        }
        return getters
    }

    private fun defaultSourceGetters(assignments: List<SaveAssignment>): List<PropertyGetter> {
        val getters = ArrayList<PropertyGetter>(assignments.size)
        for (assignment in assignments) {
            if (assignment.value == null) {
                getters.add(assignment.target)
            }
        }
        return getters
    }

    private fun requiredUpdateReturningGetters(
        customTargetGetters: List<PropertyGetter>,
        versionGetter: PropertyGetter?
    ): List<PropertyGetter> {
        val getters = ArrayList<PropertyGetter>(customTargetGetters)
        if (versionGetter != null) {
            getters.add(versionGetter)
        }
        return getters
    }

    private fun customTargetGetters(assignments: List<SaveAssignment>): List<PropertyGetter> {
        val getters = ArrayList<PropertyGetter>()
        for (assignment in assignments) {
            if (assignment.value != null) {
                getters.add(assignment.target)
            }
        }
        return getters
    }

    private fun containsDefaultAssignmentTargetProp(
        assignments: List<SaveAssignment>,
        prop: ImmutableProp
    ): Boolean {
        for (assignment in assignments) {
            if (assignment.value == null && assignment.target.prop() === prop) {
                return true
            }
        }
        return false
    }

    private fun isLoadedSourceProp(
        prop: ImmutableProp,
        entities: EntityCollection<DraftSpi>,
        knownSourceGetters: Collection<PropertyGetter>
    ): Boolean {
        if (!containsGetterProp(knownSourceGetters, prop)) {
            return false
        }
        val propId = prop.id
        for (draft in entities) {
            if (!draft.__isLoaded(propId)) {
                return false
            }
        }
        return true
    }

    private fun returningColumns(
        sqlClient: JSqlClientImplementor,
        idGetter: PropertyGetter,
        props: MutableList<ImmutableProp>?,
        logicalDeletedInfo: LogicalDeletedInfo?,
        matchGetters: List<PropertyGetter>
    ): SaveReturningColumns? {
        if (props == null) {
            return null
        }
        var logicalDeletedIndex = -1
        if (logicalDeletedInfo != null) {
            val prop = logicalDeletedInfo.prop
            if (!addScalarProp(props, prop)) {
                return null
            }
            logicalDeletedIndex = indexOfProp(props, prop)
        }
        val matchIndexes = ArrayList<Int>(matchGetters.size)
        for (getter in matchGetters) {
            val prop = getter.prop()
            if (!addScalarProp(props, prop)) {
                return null
            }
            matchIndexes.add(indexOfProp(props, prop))
        }
        val getters = ArrayList<PropertyGetter>(props.size)
        for (prop in props) {
            val propGetters = PropertyGetter.propertyGetters(sqlClient, prop)
            if (propGetters.size != 1 || !isSingleColumn(propGetters[0])) {
                return null
            }
            getters.add(propGetters[0])
        }
        if (!props[0].isId || !idGetter.prop().isId) {
            return null
        }
        return SaveReturningColumns(
            Collections.unmodifiableList(getters),
            Collections.unmodifiableList(props),
            Collections.unmodifiableList(matchIndexes),
            logicalDeletedIndex
        )
    }

    private fun addProp(props: MutableList<ImmutableProp>, prop: ImmutableProp) {
        if (!containsProp(props, prop)) {
            props.add(prop)
        }
    }

    private fun addScalarProp(props: MutableList<ImmutableProp>, prop: ImmutableProp): Boolean {
        if (containsProp(props, prop)) {
            return true
        }
        if (!SaveFetcherAnalysis.isScalarColumnProp(prop)) {
            return false
        }
        props.add(prop)
        return true
    }

    private fun containsProp(props: List<ImmutableProp>, prop: ImmutableProp): Boolean =
        indexOfProp(props, prop) != -1

    private fun indexOfProp(props: List<ImmutableProp>, prop: ImmutableProp): Int {
        val originalProp = prop.toOriginal()
        for (i in props.indices) {
            if (props[i].toOriginal() === originalProp) {
                return i
            }
        }
        return -1
    }

    private fun containsGetterProp(
        getters: Collection<PropertyGetter>,
        prop: ImmutableProp
    ): Boolean {
        val originalProp = prop.toOriginal()
        for (getter in getters) {
            if (getter.prop().toOriginal() === originalProp) {
                return true
            }
        }
        return false
    }

    private fun isReturningRequiredByFetcher(
        fetcher: Fetcher<*>,
        stageType: ImmutableType,
        requiredReturningGetters: Collection<PropertyGetter>
    ): Boolean {
        if (requiredReturningGetters.isEmpty()) {
            return false
        }
        for (prop in SaveFetcherAnalysis.of(fetcher, stageType).returningProps) {
            if (containsGetterProp(requiredReturningGetters, prop)) {
                return true
            }
        }
        return false
    }

    private fun isFetchRequired(
        ctx: SaveContext,
        fetcher: Fetcher<*>,
        entities: EntityCollection<DraftSpi>,
        idWillBeLoadedByDml: Boolean
    ): Boolean {
        val shapeMatcher = SaveShapeMatcher.forSaveInput(ctx.options)
        for (draft in entities) {
            if (!shapeMatcher.matches(draft, fetcher, false, idWillBeLoadedByDml)) {
                return true
            }
        }
        return false
    }

    private fun propertyGetters(
        sqlClient: JSqlClientImplementor,
        props: Collection<ImmutableProp>
    ): List<PropertyGetter>? {
        val getters = ArrayList<PropertyGetter>(props.size)
        for (prop in props) {
            val propGetters = PropertyGetter.propertyGetters(sqlClient, prop)
            if (propGetters.size != 1 || !isSingleColumn(propGetters[0])) {
                return null
            }
            getters.add(propGetters[0])
        }
        return getters
    }

    private fun isSingleColumn(getter: PropertyGetter): Boolean =
        getter.metadata().columnName != null

    private fun hasDuplicateKeys(
        getters: List<PropertyGetter>,
        entities: EntityCollection<DraftSpi>
    ): Boolean {
        val keys = HashSet<List<Any?>>((entities.size * 4 + 2) / 3)
        for (draft in entities) {
            if (!keys.add(keyOf(draft, getters))) {
                return true
            }
        }
        return false
    }

    private fun keyOf(draft: DraftSpi, getters: List<PropertyGetter>): List<Any?> {
        val key = ArrayList<Any?>(getters.size)
        for (getter in getters) {
            key.add(getter.get(draft))
        }
        return key
    }
}
