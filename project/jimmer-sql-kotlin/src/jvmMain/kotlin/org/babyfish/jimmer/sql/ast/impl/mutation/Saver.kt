package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.SimpleSaveResult
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.meta.MiddleTable
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.function.Consumer

open class Saver(
    private val ctx: SaveContext
) {

    constructor(
        options: SaveOptions,
        con: Connection,
        type: ImmutableType,
        fetcher: Fetcher<*>?
    ) : this(SaveContext(options, con, type, fetcher))

    @Suppress("UNCHECKED_CAST")
    open fun <E : Any> save(entity: E): SimpleSaveResult<E> {
        val immutableType = ImmutableType.get(entity.javaClass)
        validateInstantiableSaveType(immutableType, ctx.options)
        val trigger = ctx.trigger
        // single object save also call `produceList` because `fetch` may change draft
        val accepted = booleanArrayOf(true)
        val disposer: Consumer<DraftContext>? =
            if (trigger == null) null else Consumer { draftContext -> trigger.prepareSubmit(draftContext) }
        val newEntity = Internal.produceList(
            immutableType,
            Collections.singleton(entity),
            { drafts ->
                val list = drafts as List<DraftSpi>
                saveAllImpl(list)
                accepted[0] = !ctx.isRejected(list[0])
            },
            disposer
        )[0] as E
        if (trigger != null) {
            trigger.submit(ctx.options.sqlClient, ctx.con)
        }
        return SimpleSaveResult(
            ctx.affectedRowCountMap,
            entity,
            newEntity,
            accepted[0]
        )
    }

    @Suppress("UNCHECKED_CAST")
    open fun <E : Any> saveAll(entities: Collection<E>): BatchSaveResult<E> =
        saveAll(entities, true)

    @Suppress("UNCHECKED_CAST")
    open fun <E : Any> saveAll(entities: Collection<E>, submitTrigger: Boolean): BatchSaveResult<E> {
        if (entities.isEmpty()) {
            return BatchSaveResult(Collections.emptyMap(), Collections.emptyList())
        }
        val immutableType = ImmutableType.get(entities.iterator().next().javaClass)
        validateInstantiableSaveType(immutableType, ctx.options)
        val trigger = ctx.trigger
        val accepted = ArrayList<Boolean>(entities.size)
        val disposer: Consumer<DraftContext>? =
            if (trigger == null) null else Consumer { draftContext -> trigger.prepareSubmit(draftContext) }
        val newEntities = Internal.produceList(
            immutableType,
            entities,
            { drafts ->
                saveAllImpl(drafts as List<DraftSpi>)
                for (draft in drafts) {
                    accepted.add(!ctx.isRejected(draft as DraftSpi))
                }
            },
            disposer
        ) as List<E>
        if (trigger != null && submitTrigger) {
            trigger.submit(ctx.options.sqlClient, ctx.con)
        }
        val oldItr = entities.iterator()
        val newItr = newEntities.iterator()
        val items = ArrayList<BatchSaveResult.Item<E>>(entities.size)
        val acceptedItr = accepted.iterator()
        while (oldItr.hasNext() && newItr.hasNext() && acceptedItr.hasNext()) {
            items.add(
                BatchSaveResult.Item(
                    oldItr.next(),
                    newItr.next(),
                    acceptedItr.next()
                )
            )
        }
        return BatchSaveResult(ctx.affectedRowCountMap, items)
    }

    @Suppress("UNCHECKED_CAST")
    open fun <E : Any> saveAllJoinedInsert(entities: Collection<E>): BatchSaveResult<E> {
        if (entities.isEmpty()) {
            return BatchSaveResult(Collections.emptyMap(), Collections.emptyList())
        }
        val trigger = ctx.trigger
        val disposer: Consumer<DraftContext>? =
            if (trigger == null) null else Consumer { draftContext -> trigger.prepareSubmit(draftContext) }
        val newEntities = Internal.produceList(
            entities,
            { base -> (base as ImmutableSpi).__type() },
            { drafts -> saveAllJoinedInsertImpl(drafts as List<DraftSpi>) },
            disposer
        ) as List<E>
        if (trigger != null) {
            trigger.submit(ctx.options.sqlClient, ctx.con)
        }
        val oldItr = entities.iterator()
        val newItr = newEntities.iterator()
        val items = ArrayList<BatchSaveResult.Item<E>>(entities.size)
        while (oldItr.hasNext() && newItr.hasNext()) {
            items.add(
                BatchSaveResult.Item(
                    oldItr.next(),
                    newItr.next()
                )
            )
        }
        return BatchSaveResult(ctx.affectedRowCountMap, items)
    }

    private fun saveAllJoinedInsertImpl(drafts: List<DraftSpi>) {
        if (drafts.isEmpty()) {
            return
        }
        val rootType = ctx.path.type
        val inheritanceInfo = rootType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED) {
            throw AssertionError("Internal bug: mixed joined insert must target a joined inheritance root")
        }
        val groupMap = LinkedHashMap<ImmutableType, MutableList<DraftSpi>>()
        for (draft in drafts) {
            validateInstantiableSaveType(draft.__type(), ctx.options)
            groupMap.getOrPut(draft.__type()) { ArrayList() }.add(draft)
        }
        val operations = ArrayList<SaveOperation>(groupMap.size)
        for ((type, groupDrafts) in groupMap) {
            val groupCtx = SaveContext(
                ctx.options,
                ctx.con,
                type,
                ctx.fetcher,
                ctx.trigger,
                ctx.affectedRowCountMap
            )
            val groupSaver = Saver(groupCtx)
            operations.add(groupSaver.prepareSave(groupDrafts))
        }
        val selfResults = saveJoinedInsertSelf(rootType, inheritanceInfo, drafts, operations)
        for (i in operations.indices) {
            val operation = operations[i]
            operation.saver.finishSave(operation, selfResults[i])
        }
    }

    private fun saveAllImpl(drafts: List<DraftSpi>) {

        // Comment for Users
        //
        // If you need to troubleshoot complex issues or
        // are interested in studying the mechanism of
        // save-command, adding a breakpoint to this method
        // is useful.
        //
        // However, save-command saves arbitrary-shaped
        // data structures, which may involve recursion.
        //
        // Once the current method is called recursively,
        // breakpoint debugging can become very difficult
        // because you won’t know which recursive level
        // will be interrupted. In this case, setting a
        // conditional breakpoint using `ctx.path` will
        // become very helpful.

        val operation = prepareSave(drafts)
        val selfResult = saveSelf(operation)
        val acceptedDrafts = selfResult.acceptedDrafts
        if (acceptedDrafts != null) {
            for (draft in drafts) {
                if (!acceptedDrafts.contains(draft)) {
                    ctx.markRejected(draft)
                    if (ctx.options.mode != SaveMode.INSERT_IF_ABSENT) {
                        ctx.markAssociationTargetUnavailable(draft)
                    }
                }
            }
        }
        finishSave(operation, selfResult)
    }

    open fun prepareSave(drafts: List<DraftSpi>): SaveOperation {
        if (drafts.isNotEmpty() && !isIdOnlyAssociationReference(drafts)) {
            validateInstantiableSaveType(drafts[0].__type(), ctx.options)
        }
        ctx.updateWhereEnabled = SaveUpdateConditions.validate(ctx, drafts)
        validateUpdateWhereMode()
        validatePreAssociationsForUpdateWhere(drafts)

        for (prop in ctx.path.type.props.values) {
            if (isPreAssociation(prop)) {
                savePreAssociation(prop, drafts)
            }
        }
        MappedIdResolver(ctx).resolve(drafts)

        val preHandler = PreHandler.of(ctx)
        for (draft in drafts) {
            preHandler.add(draft)
        }
        return SaveOperation(this, drafts, preHandler, isOwnerAcceptanceRequired(preHandler, drafts))
    }

    private fun finishSave(operation: SaveOperation, selfResult: SaveSelfResult) {
        finishAssociations(operation, selfResult)
        // A rejected INSERT_IF_ABSENT target still needs its existing id so the parent can link to it.
        val materializeAssociationTargets =
            ctx.path.parent != null && ctx.options.mode == SaveMode.INSERT_IF_ABSENT
        SaveResultMaterializer(ctx).materialize(
            if (materializeAssociationTargets) {
                operation.drafts
            } else {
                SaveBatches.drafts(operation.drafts, selfResult.acceptedDrafts)
            },
            if (materializeAssociationTargets) {
                operation.preHandler.batches()
            } else {
                SaveBatches.selfBatches(operation.preHandler, selfResult.acceptedDrafts)
            }
        )
    }

    open fun finishAssociations(operation: SaveOperation, selfResult: SaveSelfResult) {
        val preHandler = operation.preHandler
        for (batch in SaveBatches.associationBatches(preHandler, selfResult.acceptedDrafts)) {
            for (prop in batch.shape().getterMap.keys) {
                if (isVisitable(prop) && prop.isAssociation(TargetLevel.ENTITY)) {
                    if (ctx.options.getAssociatedMode(prop) == AssociatedSaveMode.VIOLENTLY_REPLACE) {
                        clearAssociations(batch.entities(), prop)
                    }
                    savePostAssociation(prop, batch, selfResult.detach)
                }
            }
        }
    }

    private fun isIdOnlyAssociationReference(drafts: List<DraftSpi>): Boolean {
        val prop = ctx.path.prop ?: return false
        for (draft in drafts) {
            if (!ctx.backReferenceOnly && !ctx.isIdOnlyReference(draft)) {
                return false
            }
        }
        return true
    }

    private fun validatePreAssociationsForUpdateWhere(drafts: List<DraftSpi>) {
        if (!ctx.updateWhereEnabled) {
            return
        }
        for (prop in ctx.path.type.props.values) {
            if (!isPreAssociation(prop)) {
                continue
            }
            val propId = prop.id
            for (draft in drafts) {
                if (!draft.__isLoaded(propId)) {
                    continue
                }
                val target = draft.__get(propId)
                if (target != null && !ImmutableObjects.isIdOnly(target)) {
                    throw IllegalArgumentException(
                        "Cannot save the owning-side reference property \"" + prop +
                            "\" because update-where is configured for its owner type and the reference " +
                            "is neither null nor id-only; saving it before the owner may execute DML even " +
                            "if the owner is rejected"
                    )
                }
            }
        }
    }

    private fun validateUpdateWhereMode() {
        if (!ctx.updateWhereEnabled) {
            return
        }
        when (ctx.options.mode) {
            SaveMode.UPDATE_ONLY,
            SaveMode.UPSERT,
            SaveMode.NON_IDEMPOTENT_UPSERT -> return
            else -> throw IllegalArgumentException(
                "Update-where predicates can only be used with UPDATE_ONLY, UPSERT or " +
                    "NON_IDEMPOTENT_UPSERT mode"
            )
        }
    }

    private fun isPreAssociation(prop: ImmutableProp): Boolean =
        isVisitable(prop) && prop.isReference(TargetLevel.ENTITY) && prop.isColumnDefinition

    @Suppress("UNCHECKED_CAST")
    private fun setBackReference(
        prop: ImmutableProp,
        batch: Batch<DraftSpi>,
        targetCtx: SaveContext
    ): Set<DraftSpi> {
        var references: MutableSet<DraftSpi>? = null
        val backProp = prop.mappedBy
        if (backProp != null && backProp.isColumnDefinition) {
            val parentType = prop.declaringType
            val idPropId = batch.shape().type.idProp.id
            val propId = prop.id
            val backPropId = backProp.id
            for (draft in batch.entities()) {
                if (draft.__isLoaded(idPropId)) {
                    val idOnlyParent: Any? =
                        ImmutableObjects.makeIdOnly<Any?>(parentType, draft.__get(idPropId))
                    val associated = draft.__get(propId)
                    if (associated is Collection<*>) {
                        for (child in associated as List<DraftSpi>) {
                            if (targetCtx.isIdOnlyReference(child)) {
                                if (references == null) {
                                    references = Collections.newSetFromMap(
                                        IdentityHashMap<DraftSpi, Boolean>()
                                    )
                                }
                                references.add(child)
                            }
                            child.__set(backPropId, idOnlyParent)
                        }
                    } else if (associated is DraftSpi) {
                        if (targetCtx.isIdOnlyReference(associated)) {
                            if (references == null) {
                                references = Collections.newSetFromMap(
                                    IdentityHashMap<DraftSpi, Boolean>()
                                )
                            }
                            references.add(associated)
                        }
                        associated.__set(backPropId, idOnlyParent)
                    }
                }
            }
        }
        return references ?: Collections.emptySet()
    }

    private fun savePreAssociation(prop: ImmutableProp, drafts: List<DraftSpi>) {
        val targetSaver = Saver(ctx.prop(prop))
        val targets = ArrayList<DraftSpi>(drafts.size)
        val targetPropId = prop.id
        for (draft in drafts) {
            if (draft.__isLoaded(targetPropId)) {
                val target = draft.__get(targetPropId) as DraftSpi?
                if (target != null) {
                    targets.add(target)
                } else if (!prop.isNullable || prop.isInputNotNull) {
                    targetSaver.ctx.throwNullTarget()
                }
            }
        }
        if (targets.isNotEmpty()) {
            targetSaver.saveAllImpl(targets)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun savePostAssociation(
        prop: ImmutableProp,
        batch: Batch<DraftSpi>,
        detachOtherSiblings: Boolean
    ) {
        val targetSaver = Saver(ctx.prop(prop))

        if (isReadOnlyMiddleTable(prop)) {
            targetSaver.ctx.throwReadonlyMiddleTable()
        }
        if (prop.isRemote && prop.mappedBy != null) {
            targetSaver.ctx.throwReversedRemoteAssociation()
        }
        if (prop.sqlTemplate is JoinTemplate) {
            targetSaver.ctx.throwUnstructuredAssociation()
        }

        // Capture reference intent before injecting the FK: a framework-owned backlink is not entity input.
        val references = setBackReference(prop, batch, targetSaver.ctx)
        val collectedTargets = ArrayList<DraftSpi>(batch.entities().size)
        val targetPropId = prop.id
        for (draft in batch.entities()) {
            val value = draft.__get(targetPropId)
            if (value is List<*>) {
                collectedTargets.addAll(value as List<DraftSpi>)
            } else if (value != null) {
                collectedTargets.add(value as DraftSpi)
            } else if (!prop.isNullable || prop.isInputNotNull) {
                targetSaver.ctx.throwNullTarget()
            }
        }
        var targets: List<DraftSpi> = collectedTargets
        if (references.isNotEmpty()) {
            val referenceTargets: List<DraftSpi>
            if (references.size == targets.size) {
                referenceTargets = targets
                targets = Collections.emptyList()
            } else {
                val refs = ArrayList<DraftSpi>(references.size)
                val entityTargets = ArrayList<DraftSpi>()
                for (target in targets) {
                    if (references.contains(target)) {
                        refs.add(target)
                    } else {
                        entityTargets.add(target)
                    }
                }
                referenceTargets = refs
                targets = entityTargets
            }
            Saver(targetSaver.ctx.backReferenceOnly()).saveAllImpl(referenceTargets)
        }
        if (targets.isNotEmpty()) {
            targetSaver.saveAllImpl(targets)
        }

        updateAssociations(
            batch,
            prop,
            detachOtherSiblings,
            targetSaver
        )
    }

    private fun isVisitable(prop: ImmutableProp): Boolean {
        val backRef = ctx.backReferenceProp
        return backRef == null || backRef !== prop
    }

    private fun saveSelf(operation: SaveOperation): SaveSelfResult =
        saveSelf(operation.preHandler, operation.ownerAcceptanceRequired)

    private fun saveJoinedInsertSelf(
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        drafts: List<DraftSpi>,
        operations: List<SaveOperation>
    ): List<SaveSelfResult> {
        val selfDrafts: MutableSet<DraftSpi> =
            Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        val results = ArrayList<SaveSelfResult>(operations.size)
        for (operation in operations) {
            var detach = false
            if (operation.ownerAcceptanceRequired) {
                throw AssertionError("Internal bug: INSERT_ONLY cannot require owner acceptance")
            }
            for (batch in operation.preHandler.batches()) {
                if (batch.mode() != SaveMode.INSERT_ONLY) {
                    throw AssertionError("Internal bug: mixed joined insert can only handle INSERT_ONLY batches")
                }
                if (isDetachRequired(batch.mode())) {
                    detach = true
                }
                selfDrafts.addAll(batch.entities())
            }
            results.add(SaveSelfResult(detach, null))
        }
        if (selfDrafts.isEmpty()) {
            return results
        }
        insertJoinedRootStages(rootType, inheritanceInfo, drafts, selfDrafts)
        insertJoinedChildStages(rootType, drafts, selfDrafts)
        return results
    }

    private fun insertJoinedRootStages(
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        drafts: List<DraftSpi>,
        selfDrafts: Set<DraftSpi>
    ) {
        val sqlClient = ctx.options.sqlClient
        val groupMap = LinkedHashMap<Shape, StageGroup>()
        for (draft in drafts) {
            if (!selfDrafts.contains(draft)) {
                continue
            }
            val shape = Operator.joinedRootShape(sqlClient, rootType, draft)
            groupMap.getOrPut(shape) { StageGroup(rootType, shape) }.entities.add(draft)
        }
        val operator = Operator(ctx)
        for (group in groupMap.values) {
            operator.insertJoinedRoot(
                SaveBatches.of(group.shape, group.entities, SaveMode.INSERT_ONLY, SaveMode.INSERT_ONLY),
                inheritanceInfo
            )
        }
    }

    private fun insertJoinedChildStages(
        rootType: ImmutableType,
        drafts: List<DraftSpi>,
        selfDrafts: Set<DraftSpi>
    ) {
        val sqlClient = ctx.options.sqlClient
        val groupMap = LinkedHashMap<StageKey, StageGroup>()
        for (draft in drafts) {
            if (!selfDrafts.contains(draft)) {
                continue
            }
            var previousTableType = rootType
            for (tableType in Operator.joinedTableTypes(rootType, draft.__type())) {
                val shape = Operator.joinedStageShape(sqlClient, previousTableType, tableType, draft)
                val key = StageKey(tableType, shape)
                groupMap.getOrPut(key) { StageGroup(tableType, shape) }.entities.add(draft)
                previousTableType = tableType
            }
        }
        for (group in groupMap.values) {
            val stageCtx = SaveContext(
                ctx.options,
                ctx.con,
                group.tableType,
                ctx.fetcher,
                ctx.trigger,
                ctx.affectedRowCountMap
            )
            Operator(stageCtx).insertJoinedStage(
                SaveBatches.of(group.shape, group.entities, SaveMode.INSERT_ONLY, SaveMode.INSERT_ONLY),
                group.tableType
            )
        }
    }

    private fun saveSelf(preHandler: PreHandler, ownerAcceptanceRequired: Boolean): SaveSelfResult {
        val operator = Operator(ctx, ownerAcceptanceRequired)
        var detach = false
        if (!ownerAcceptanceRequired) {
            for (batch in preHandler.batches()) {
                if (isDetachRequired(batch.mode())) {
                    detach = true
                }
                saveBatch(preHandler, operator, batch)
            }
            return SaveSelfResult(detach, null)
        }

        val acceptedDrafts: MutableSet<DraftSpi> =
            Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        for (batch in preHandler.batches()) {
            if (isDetachRequired(batch.mode())) {
                detach = true
            }
            val mutationRows = saveBatch(preHandler, operator, batch)
            val rowsAcceptedDrafts = mutationRows.acceptedDrafts
            if (rowsAcceptedDrafts != null) {
                acceptedDrafts.addAll(rowsAcceptedDrafts)
            } else {
                acceptedDrafts.addAll(batch.entities())
            }
            if (batch.mode() == SaveMode.UPDATE_ONLY) {
                for (draft in batch.entities()) {
                    if (ctx.isPreselectedAccepted(draft)) {
                        acceptedDrafts.add(draft)
                    }
                }
            }
        }
        return SaveSelfResult(detach, acceptedDrafts)
    }

    private fun saveBatch(
        preHandler: PreHandler,
        operator: Operator,
        batch: Batch<DraftSpi>
    ): Operator.MutationRows =
        when (batch.mode()) {
            SaveMode.INSERT_ONLY -> operator.insert(batch)
            SaveMode.INSERT_IF_ABSENT -> operator.upsert(batch, true)
            SaveMode.UPDATE_ONLY -> operator.update(
                preHandler.originalIdObjMap(),
                preHandler.originalkeyObjMap(),
                batch
            )
            else -> operator.upsert(batch, false)
        }

    private fun isOwnerAcceptanceRequired(
        preHandler: PreHandler,
        drafts: List<DraftSpi>
    ): Boolean {
        if (!isOwnerAcceptanceMode()) {
            return false
        }
        if (ctx.options.isForceMatchedUpdate) {
            return true
        }
        if (ctx.options.mode == SaveMode.INSERT_IF_ABSENT) {
            return true
        }
        if (ctx.updateWhereEnabled) {
            return true
        }
        if (hasSingleTableDiscriminatorGuard(preHandler, drafts)) {
            return true
        }
        if (isJoinedTypeBranchTarget()) {
            return ctx.trigger != null || hasLoadedPostAssociation(preHandler)
        }
        return ctx.options.getOptimisticLockCondition(ctx.path.type) != null &&
            hasLoadedPostAssociation(preHandler)
    }

    private fun hasSingleTableDiscriminatorGuard(
        preHandler: PreHandler,
        drafts: List<DraftSpi>
    ): Boolean {
        for (draft in drafts) {
            if (hasSingleTableDiscriminatorGuard(draft.__type())) {
                return true
            }
        }
        for (batch in preHandler.batches()) {
            if (hasSingleTableDiscriminatorGuard(batch.shape().type)) {
                return true
            }
        }
        return false
    }

    private fun hasSingleTableDiscriminatorGuard(type: ImmutableType): Boolean {
        val inheritanceInfo = type.inheritanceInfo
        return inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE &&
            !ctx.options.isTypeChangeAllowed(type) &&
            Operator.discriminatorGuardProp(ctx.options, inheritanceInfo, type) != null
    }

    private fun hasLoadedPostAssociation(preHandler: PreHandler): Boolean {
        for (batch in preHandler.batches()) {
            for (draft in batch.entities()) {
                for (prop in draft.__type().props.values) {
                    if (isVisitable(prop) &&
                        prop.isAssociation(TargetLevel.ENTITY) &&
                        !prop.isColumnDefinition &&
                        draft.__isLoaded(prop.id)
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun isOwnerAcceptanceMode(): Boolean =
        when (ctx.options.mode) {
            SaveMode.INSERT_IF_ABSENT,
            SaveMode.UPDATE_ONLY,
            SaveMode.UPSERT,
            SaveMode.NON_IDEMPOTENT_UPSERT -> true
            else -> false
        }

    private fun isJoinedTypeBranchTarget(): Boolean {
        val type = ctx.path.type
        val inheritanceInfo = type.inheritanceInfo
        return inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
    }

    private fun clearAssociations(rows: Collection<ImmutableSpi>, prop: ImmutableProp) {
        var subOperator: ChildTableOperator? = null
        var middleTableOperator: MiddleTableOperator? = null
        if (prop.isMiddleTableDefinition) {
            middleTableOperator = MiddleTableOperator(
                ctx.prop(prop),
                ctx.options.deleteMode == DeleteMode.LOGICAL
            )
        } else {
            val mappedBy = prop.mappedBy
            if (mappedBy != null) {
                if (mappedBy.isColumnDefinition) {
                    subOperator = ChildTableOperator(
                        DeleteContext(
                            DeleteOptions.detach(ctx.options),
                            ctx.con,
                            ctx.trigger,
                            ctx.affectedRowCountMap,
                            ctx.path.to(prop)
                        ),
                        ctx.options.isDissociationLogicalDeleteEnabled
                    )
                } else if (mappedBy.isMiddleTableDefinition) {
                    middleTableOperator = MiddleTableOperator(
                        ctx.prop(prop),
                        ctx.options.deleteMode == DeleteMode.LOGICAL
                    )
                }
            }
        }
        if (subOperator == null && middleTableOperator == null) {
            return
        }
        val noTargetIdPairs: IdPairs.Retain = NoTargetEntityIdPairsImpl(rows)
        if (subOperator != null) {
            subOperator.disconnectExcept(noTargetIdPairs, true)
        }
        if (middleTableOperator != null) {
            middleTableOperator.disconnectExcept(noTargetIdPairs)
        }
    }

    private fun updateAssociations(
        batch: Batch<DraftSpi>,
        prop: ImmutableProp,
        detach: Boolean,
        targetSaver: Saver
    ) {
        var subOperator: ChildTableOperator? = null
        var middleTableOperator: MiddleTableOperator? = null
        if (prop.isMiddleTableDefinition) {
            middleTableOperator = MiddleTableOperator(
                ctx.prop(prop),
                ctx.options.deleteMode == DeleteMode.LOGICAL
            )
        } else {
            val mappedBy = prop.mappedBy
            if (mappedBy != null) {
                if (mappedBy.isColumnDefinition) {
                    subOperator = ChildTableOperator(
                        DeleteContext(
                            DeleteOptions.detach(ctx.options),
                            ctx.con,
                            ctx.trigger,
                            ctx.affectedRowCountMap,
                            ctx.path.to(prop)
                        ),
                        ctx.options.isDissociationLogicalDeleteEnabled
                    )
                } else if (mappedBy.isMiddleTableDefinition) {
                    middleTableOperator = MiddleTableOperator(
                        ctx.prop(prop),
                        ctx.options.deleteMode == DeleteMode.LOGICAL
                    )
                }
            }
        }
        if (subOperator == null && middleTableOperator == null) {
            return
        }
        val targetIdPropId = prop.targetType.idProp.id
        val retainedIdPairs = IdPairs.retain(batch.entities(), prop) { target ->
            target.__isLoaded(targetIdPropId) &&
                !targetSaver.ctx.isAssociationTargetUnavailable(target as DraftSpi)
        }
        if (subOperator != null &&
            detach &&
            ctx.options.getAssociatedMode(prop) == AssociatedSaveMode.REPLACE
        ) {
            subOperator.disconnectExcept(retainedIdPairs, true)
        }
        if (middleTableOperator != null) {
            if (detach) {
                when (ctx.options.getAssociatedMode(prop)) {
                    AssociatedSaveMode.APPEND,
                    AssociatedSaveMode.VIOLENTLY_REPLACE -> middleTableOperator.append(retainedIdPairs)
                    AssociatedSaveMode.UPDATE,
                    AssociatedSaveMode.MERGE,
                    AssociatedSaveMode.APPEND_IF_ABSENT -> middleTableOperator.merge(retainedIdPairs)
                    else -> middleTableOperator.replace(retainedIdPairs)
                }
            } else {
                middleTableOperator.append(retainedIdPairs)
            }
        }
    }

    private fun isReadOnlyMiddleTable(prop: ImmutableProp): Boolean {
        var prop = prop
        val mappedBy = prop.mappedBy
        if (mappedBy != null) {
            prop = mappedBy
        }
        if (prop.isMiddleTableDefinition) {
            val middleTable: MiddleTable = prop.getStorage(ctx.options.sqlClient.metadataStrategy)
            return middleTable.isReadonly
        }
        return false
    }

    private class StageKey(
        val tableType: ImmutableType,
        val shape: Shape
    ) {

        override fun hashCode(): Int = tableType.hashCode() * 31 + shape.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is StageKey) {
                return false
            }
            return tableType === other.tableType && shape == other.shape
        }
    }

    private class StageGroup(
        val tableType: ImmutableType,
        val shape: Shape
    ) {
        val entities: EntityList<DraftSpi> = EntityList()
    }

    companion object {

        @JvmStatic
        fun validateInstantiableSaveType(type: ImmutableType, options: SaveOptions) {
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo == null) {
                return
            }
            val resolvedMode = TypeMatchModes.resolve(type, options.getTypeMatchMode(type))
            if (resolvedMode == TypeMatchMode.POLYMORPHIC && options.isTypeChangeAllowed(type)) {
                throw IllegalArgumentException(
                    "Cannot save inheritance entity type \"" +
                        type +
                        "\" with " +
                        TypeMatchMode.POLYMORPHIC +
                        " type match mode because typeChangeAllowed is true"
                )
            }
            if (type.isInstantiable) {
                return
            }
            if (inheritanceInfo.rootType === type &&
                options.mode == SaveMode.UPDATE_ONLY &&
                !options.isTypeChangeAllowed(type) &&
                resolvedMode == TypeMatchMode.POLYMORPHIC
            ) {
                return
            }
            throw IllegalArgumentException(
                "Cannot save inheritance entity type \"" +
                    type +
                    "\" because it is abstract; only UPDATE_ONLY with typeChangeAllowed=false and " +
                    "typeMatchMode=AUTO/POLYMORPHIC is allowed"
            )
        }

        @JvmStatic
        fun isDetachRequired(mode: SaveMode): Boolean =
            mode != SaveMode.INSERT_ONLY && mode != SaveMode.INSERT_IF_ABSENT
    }
}
