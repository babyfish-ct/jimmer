package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap
import java.util.LinkedHashMap
import java.util.function.Consumer

class JoinedMixedSave(private val ctx: SaveContext) {

    @Suppress("UNCHECKED_CAST")
    fun <E : Any> saveAll(entities: Collection<E>): BatchSaveResult<E> {
        if (entities.isEmpty()) {
            return BatchSaveResult(Collections.emptyMap(), Collections.emptyList())
        }
        val trigger: MutationTrigger? = ctx.trigger
        val disposer: Consumer<DraftContext>? =
            if (trigger == null) null else Consumer { draftContext -> trigger.prepareSubmit(draftContext) }
        val newEntities: List<E> = Internal.produceList(
            entities,
            { base -> (base as ImmutableSpi).__type() },
            { drafts -> save(drafts as List<DraftSpi>) },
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

    private fun save(drafts: List<DraftSpi>) {
        if (drafts.isEmpty()) {
            return
        }
        val rootType = ctx.path.type
        val inheritanceInfo = rootType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED) {
            throw AssertionError("Internal bug: mixed joined save must target a joined inheritance root")
        }
        val groupMap = LinkedHashMap<ImmutableType, MutableList<DraftSpi>>()
        for (draft in drafts) {
            Saver.validateInstantiableSaveType(draft.__type(), ctx.options)
            groupMap.computeIfAbsent(draft.__type()) { ArrayList() }.add(draft)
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
        val selfResults = saveSelf(rootType, inheritanceInfo, operations)
        for (i in operations.indices) {
            val operation = operations[i]
            operation.saver.finishAssociations(operation, selfResults[i])
        }
        val acceptedDrafts = SaveBatches.acceptedDrafts(operations, selfResults)
        SaveResultMaterializer(ctx).materialize(
            SaveBatches.drafts(drafts, acceptedDrafts),
            SaveBatches.selfBatches(operations, selfResults)
        )
    }

    private fun saveSelf(
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        operations: List<SaveOperation>
    ): List<SaveSelfResult> {
        val rootGroupMap = LinkedHashMap<RootStageKey, RootStageGroup>()
        var detach = false
        for (operation in operations) {
            for (batch in operation.preHandler.batches()) {
                if (Saver.isDetachRequired(batch.mode())) {
                    detach = true
                }
                val sample = batch.entities().iterator().next()
                val rootShape = Operator.joinedRootShape(ctx.options.sqlClient, rootType, sample)
                val key = RootStageKey(rootShape, batch.mode(), batch.originalMode())
                rootGroupMap
                    .computeIfAbsent(key) { RootStageGroup(rootShape, batch.mode(), batch.originalMode()) }
                    .entities
                    .addAll(batch.entities())
            }
        }
        val acceptedDrafts: MutableSet<DraftSpi> =
            Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        val rootOperator = Operator(ctx)
        for (group in rootGroupMap.values) {
            val rowCounts = saveRootStage(rootOperator, group, inheritanceInfo)
            SaveBatches.collectAcceptedDrafts(acceptedDrafts, group.entities, rowCounts)
        }
        saveChildStages(rootType, inheritanceInfo, operations, acceptedDrafts)
        val results = ArrayList<SaveSelfResult>(operations.size)
        for (operation in operations) {
            val operationAcceptedDrafts: MutableSet<DraftSpi> =
                Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
            for (batch in operation.preHandler.batches()) {
                for (draft in batch.entities()) {
                    if (acceptedDrafts.contains(draft)) {
                        operationAcceptedDrafts.add(draft)
                    }
                }
            }
            results.add(SaveSelfResult(detach, operationAcceptedDrafts))
        }
        return results
    }

    private fun saveRootStage(
        rootOperator: Operator,
        group: RootStageGroup,
        inheritanceInfo: InheritanceInfo
    ): IntArray {
        val batch = SaveBatches.of(group.shape, group.entities, group.mode, group.originalMode)
        return when (group.mode) {
            SaveMode.INSERT_ONLY -> {
                rootOperator.insertJoinedRoot(batch, inheritanceInfo)
                SaveBatches.acceptedRowCounts(group.entities.size)
            }
            SaveMode.INSERT_IF_ABSENT ->
                rootOperator.upsertJoinedRootStage(batch, inheritanceInfo, true, false, false)
            SaveMode.UPDATE_ONLY ->
                rootOperator.updateJoinedRootStage(null, null, batch, inheritanceInfo, false, false)
            else ->
                rootOperator.upsertJoinedRootStage(batch, inheritanceInfo, false, true, false)
        }
    }

    private fun saveChildStages(
        rootType: ImmutableType,
        inheritanceInfo: InheritanceInfo,
        operations: List<SaveOperation>,
        acceptedDrafts: Set<DraftSpi>
    ) {
        val sqlClient: JSqlClientImplementor = ctx.options.sqlClient
        val groupMap = LinkedHashMap<ChildStageKey, ChildStageGroup>()
        for (operation in operations) {
            for (batch in operation.preHandler.batches()) {
                for (draft in batch.entities()) {
                    if (!acceptedDrafts.contains(draft)) {
                        continue
                    }
                    var previousTableType = rootType
                    for (tableType in Operator.joinedTableTypes(rootType, draft.__type())) {
                        val shape = Operator.joinedStageShape(sqlClient, previousTableType, tableType, draft)
                        val key = ChildStageKey(tableType, shape, batch.mode(), batch.originalMode())
                        groupMap.computeIfAbsent(
                            key
                        ) { ChildStageGroup(tableType, shape, batch.mode(), batch.originalMode()) }
                            .entities.add(draft)
                        previousTableType = tableType
                    }
                }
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
            val operator = Operator(stageCtx)
            val batch = SaveBatches.of(group.shape, group.entities, group.mode, group.originalMode)
            when (group.mode) {
                SaveMode.INSERT_ONLY, SaveMode.INSERT_IF_ABSENT ->
                    operator.insertJoinedStage(batch, group.tableType)
                SaveMode.UPDATE_ONLY ->
                    operator.updateJoinedStage(batch, group.tableType, rootType, inheritanceInfo)
                else ->
                    operator.upsertJoinedStage(batch, group.tableType)
            }
        }
    }

    private class RootStageKey(
        val shape: Shape,
        val mode: SaveMode,
        val originalMode: SaveMode
    ) {

        override fun hashCode(): Int {
            var hash = shape.hashCode()
            hash = hash * 31 + mode.hashCode()
            hash = hash * 31 + originalMode.hashCode()
            return hash
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is RootStageKey) {
                return false
            }
            return shape == other.shape &&
                mode == other.mode &&
                originalMode == other.originalMode
        }
    }

    private class RootStageGroup(
        val shape: Shape,
        val mode: SaveMode,
        val originalMode: SaveMode
    ) {
        val entities: EntityList<DraftSpi> = EntityList()
    }

    private class ChildStageKey(
        val tableType: ImmutableType,
        val shape: Shape,
        val mode: SaveMode,
        val originalMode: SaveMode
    ) {

        override fun hashCode(): Int {
            var hash = tableType.hashCode()
            hash = hash * 31 + shape.hashCode()
            hash = hash * 31 + mode.hashCode()
            hash = hash * 31 + originalMode.hashCode()
            return hash
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is ChildStageKey) {
                return false
            }
            return tableType === other.tableType &&
                shape == other.shape &&
                mode == other.mode &&
                originalMode == other.originalMode
        }
    }

    private class ChildStageGroup(
        val tableType: ImmutableType,
        val shape: Shape,
        val mode: SaveMode,
        val originalMode: SaveMode
    ) {
        val entities: EntityList<DraftSpi> = EntityList()
    }
}
