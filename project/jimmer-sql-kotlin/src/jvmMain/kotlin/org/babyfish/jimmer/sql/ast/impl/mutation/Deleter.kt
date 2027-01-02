package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinedTableDissociateAction
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteResult
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.SqlFunction
import java.sql.Connection
import java.sql.PreparedStatement
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.function.Function
import java.util.function.Predicate

open class Deleter(
    type: ImmutableType,
    options: DeleteOptions,
    con: Connection,
    trigger: MutationTrigger?,
    affectedRowCountMap: MutableMap<AffectedTable, Int>
) {

    private val ctx: DeleteContext = DeleteContext(
        options,
        con,
        trigger,
        affectedRowCountMap,
        MutationPath.root(type)
    )

    private var ids: MutableSet<Any?>? = null

    private var rowMap: MutableMap<Any?, ImmutableSpi>? = null

    open fun addIds(ids: Collection<Any?>) {
        if (ids.isEmpty()) {
            return
        }
        val existingRowMap = this.rowMap
        if (existingRowMap != null && existingRowMap.isNotEmpty()) {
            throw IllegalStateException("addRows has been called")
        }
        val set: MutableSet<Any?> = this.ids ?: LinkedHashSet<Any?>(
            (ids.size * 4 + 2) / 3
        ).also { this.ids = it }
        val boxedIdType: Class<*> = Classes.boxTypeOf(ctx.path.type.idProp!!.returnClass)
        for (id in ids) {
            if (id == null) {
                continue
            }
            if (!boxedIdType.isAssignableFrom(id.javaClass)) {
                throw IllegalArgumentException(
                    "Illegal id \"" +
                        id +
                        "\", the expected id type is \"" +
                        boxedIdType.name +
                        "\" but the actual id type is \"" +
                        id.javaClass.name +
                        "\""
                )
            }
            set.add(id)
        }
    }

    open fun addRows(rows: Collection<ImmutableSpi>) {
        if (rows.isEmpty()) {
            return
        }
        val existingIds = this.ids
        if (existingIds != null && existingIds.isNotEmpty()) {
            throw IllegalStateException("addIds has been called")
        }
        val type = ctx.path.type
        val idPropId = type.idProp!!.id
        val rowMap: MutableMap<Any?, ImmutableSpi> = this.rowMap ?: LinkedHashMap<Any?, ImmutableSpi>(
            (rows.size * 4 + 2) / 3
        ).also { this.rowMap = it }
        for (row in rows) {
            if (!type.isAssignableFrom(row.__type())) {
                throw IllegalArgumentException(
                    "Illegal row \"" +
                        row +
                        "\", the expected id type is \"" +
                        type +
                        "\" but the actual id type is \"" +
                        row.__type() +
                        "\""
                )
            }
            rowMap[row.__get(idPropId)] = row
        }
    }

    open fun execute(): DeleteResult {
        val input = drainInput()
            ?: return DeleteResult(Collections.emptyMap<AffectedTable, Int>())
        val inheritanceInfo = ctx.path.type.inheritanceInfo
        val deletedTypes = InheritanceMutationUtils.deletedTypes(
            inheritanceInfo,
            ctx.path.type,
            ctx.options.typeMatchMode
        )
        if (isStagedJoinedExactDeleteAvailable(inheritanceInfo, deletedTypes)) {
            return finish(executeStagedJoinedExactDelete(input.ids))
        }

        val cleanup = associationCleanup()
        val scope = resolveDeleteScope(input, inheritanceInfo, deletedTypes, cleanup)
        disconnectDeleteScope(scope, cleanup)
        return finish(executeDeleteScope(scope))
    }

    private fun drainInput(): DeleteInput? {
        val ids = this.ids
        val rowMap = this.rowMap
        if (ids == null && rowMap == null) {
            return null
        }
        this.ids = null
        this.rowMap = null
        return DeleteInput(
            if (ids != null) ids else rowMap!!.keys,
            rowMap
        )
    }

    private fun resolveDeleteScope(
        input: DeleteInput,
        inheritanceInfo: InheritanceInfo?,
        deletedTypes: Collection<ImmutableType>,
        cleanup: AssociationCleanup
    ): DeleteScope {
        if (inheritanceInfo == null ||
            cleanup.isEmpty() &&
                !isJoinedTypeBranchCleanupRequired(inheritanceInfo, deletedTypes)
        ) {
            return DeleteScope(input.ids, input.rowMap, null, null)
        }
        val acceptedTargets = resolveAcceptedTargets(
            input.ids,
            input.rowMap,
            inheritanceInfo,
            deletedTypes
        )
        val acceptedIds = acceptedTargets.ids()
        if (acceptedIds.isEmpty()) {
            return DeleteScope(Collections.emptySet(), null, acceptedTargets, inheritanceInfo)
        }
        return DeleteScope(
            acceptedIds,
            if (input.rowMap != null) filterRowMap(input.rowMap, acceptedIds) else null,
            acceptedTargets,
            inheritanceInfo
        )
    }

    private fun disconnectDeleteScope(
        scope: DeleteScope,
        cleanup: AssociationCleanup
    ) {
        if (scope.ids.isEmpty()) {
            return
        }
        if (scope.acceptedTargets != null) {
            disconnectAcceptedTargets(scope.acceptedTargets, scope.inheritanceInfo!!)
        } else {
            cleanup.disconnect(scope.ids)
        }
    }

    private fun executeDeleteScope(scope: DeleteScope): Int {
        if (scope.ids.isEmpty()) {
            return 0
        }
        return executeImpl(
            scope.ids,
            scope.rowMap,
            if (scope.acceptedTargets != null) {
                scope.acceptedTargets.joinedTypeBranchTableIdMap(
                    scope.inheritanceInfo!!.rootType,
                    ctx.options.sqlClient.metadataStrategy
                )
            } else {
                null
            },
            ctx.getOptions().exceptionTranslator
        )
    }

    private fun finish(rowCount: Int): DeleteResult {
        if (ctx.trigger != null) {
            ctx.trigger!!.submit(ctx.options.sqlClient, ctx.con)
        }

        AffectedRows.add(ctx.affectedRowCountMap, ctx.path.type, rowCount)
        return DeleteResult(ctx.affectedRowCountMap)
    }

    private fun isStagedJoinedExactDeleteAvailable(
        inheritanceInfo: InheritanceInfo?,
        deletedTypes: Collection<ImmutableType>
    ): Boolean {
        if (inheritanceInfo == null ||
            ctx.isLogicalDeleted() ||
            TypeMatchModes.isPolymorphic(ctx.path.type, ctx.options.typeMatchMode) ||
            ctx.trigger != null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.joinedTableDissociateAction != JoinedTableDissociateAction.DELETE ||
            deletedTypes.size != 1
        ) {
            return false
        }
        val type = deletedTypes.iterator().next()
        return type !== inheritanceInfo.rootType && !type.hasDerivedTypes()
    }

    private fun executeStagedJoinedExactDelete(ids: Collection<Any?>): Int {
        val inheritanceInfo = ctx.path.type.inheritanceInfo!!
        val rootType = inheritanceInfo.rootType
        val stageTypes = InheritanceMutationUtils.joinedTableTypes(rootType, ctx.path.type)
        var acceptedIds: Collection<Any?> = ids
        for (stageType in stageTypes) {
            associationCleanup(stageType, true).disconnect(acceptedIds)
            acceptedIds = deleteJoinedStageRows(stageType, acceptedIds)
            if (acceptedIds.isEmpty()) {
                return 0
            }
        }
        associationCleanup(rootType, true).disconnect(acceptedIds)
        val rowCount = deleteFromSingleTable(
            ctx.options.sqlClient,
            ctx.con,
            rootType,
            Collections.singleton(ctx.path.type),
            acceptedIds,
            null,
            null,
            ctx.options.exceptionTranslator
        )
        if (rowCount != acceptedIds.size) {
            throw ExecutionException(
                "Cannot complete staged joined inheritance delete for \"" +
                    ctx.path.type +
                    "\" because a parent stage was not accepted after a type-branch stage had been deleted"
            )
        }
        return rowCount
    }

    private fun deleteJoinedStageRows(
        stageType: ImmutableType,
        ids: Collection<Any?>
    ): Set<Any?> {
        if (ids.isEmpty()) {
            return Collections.emptySet()
        }
        if (ids.size == 1 ||
            ctx.options.isBatchForbidden ||
            ctx.options.sqlClient.dialect.isBatchDumb() ||
            ValueGetter.valueGetters(ctx.options.sqlClient, stageType.idProp!!).size != 1
        ) {
            val acceptedIds = LinkedHashSet<Any?>()
            for (id in ids) {
                val rowCount = deleteJoinedStageRowsOneByOne(
                    stageType,
                    Collections.singleton<Any?>(id)
                )
                if (rowCount != 0) {
                    acceptedIds.add(id)
                }
            }
            return acceptedIds
        }
        return deleteJoinedStageRowsByBatch(stageType, ids)
    }

    private fun deleteJoinedStageRowsOneByOne(
        stageType: ImmutableType,
        ids: Collection<Any?>
    ): Int {
        val builder = SqlBuilder(AstContext(ctx.options.sqlClient))
        builder.sql("delete from ")
            .sql(stageType.getTableName(ctx.options.sqlClient.metadataStrategy))
            .sql(" where ")
        ComparisonPredicates.renderIn(
            false,
            ValueGetter.valueGetters(ctx.options.sqlClient, stageType.idProp!!),
            ids,
            builder
        )
        return execute(ctx.options.sqlClient, ctx.con, builder, ctx.options.exceptionTranslator)
    }

    private fun deleteJoinedStageRowsByBatch(
        stageType: ImmutableType,
        ids: Collection<Any?>
    ): Set<Any?> {
        val sqlClient = ctx.options.sqlClient
        val builder = BatchSqlBuilder(sqlClient)
        val idGetters = ValueGetter.valueGetters(sqlClient, stageType.idProp!!)
        builder.sql("delete from ")
            .sql(stageType.getTableName(sqlClient.metadataStrategy))
            .sql(" where ")
        builder.enter(AbstractSqlBuilder.ScopeType.AND)
        for (idGetter in idGetters) {
            builder.separator()
                .sql(idGetter)
                .sql(" = ")
                .variable(idGetter)
        }
        builder.leave()
        val tuple: Tuple3<String, BatchSqlBuilder.VariableMapper, List<Int>?> = builder.build()
        val batchContext = sqlClient
            .executor
            .executeBatch(
                ctx.con,
                tuple._1,
                null,
                ExecutionPurpose.command(QueryReason.NONE),
                sqlClient,
                sqlClient.isConstraintViolationTranslatable
            )
        var rowCounts: IntArray? = null
        try {
            for (id in ids) {
                batchContext.add(tuple._2.variables(id) as List<Any>)
            }
            rowCounts = batchContext.execute { ex, args ->
                val exceptionTranslator = ctx.options.exceptionTranslator
                if (exceptionTranslator != null) {
                    (exceptionTranslator as ExceptionTranslator<Exception>).translate(ex, args) ?: ex
                } else {
                    ex
                }
            }
        } finally {
            batchContext.close()
        }
        val acceptedIds = LinkedHashSet<Any?>()
        var index = 0
        for (id in ids) {
            if (index < rowCounts!!.size && rowCounts[index++] != 0) {
                acceptedIds.add(id)
            }
        }
        return acceptedIds
    }

    private fun associationCleanupContexts(): List<DeleteContext> {
        if (!TypeMatchModes.isPolymorphic(ctx.path.type, ctx.options.typeMatchMode) ||
            ctx.path.parent != null
        ) {
            return Collections.singletonList(ctx)
        }
        val inheritanceInfo = ctx.path.type.inheritanceInfo
            ?: return Collections.singletonList(ctx)
        val deletedTypes = InheritanceMutationUtils.deletedTypes(
            inheritanceInfo,
            ctx.path.type,
            TypeMatchMode.POLYMORPHIC
        )
        if (deletedTypes.size == 1 && deletedTypes.iterator().next() === ctx.path.type) {
            return Collections.singletonList(ctx)
        }
        val contexts = ArrayList<DeleteContext>(deletedTypes.size + 1)
        contexts.add(ctx)
        for (deletedType in deletedTypes) {
            if (deletedType !== ctx.path.type) {
                contexts.add(
                    DeleteContext(
                        ctx.options,
                        ctx.con,
                        ctx.trigger,
                        ctx.affectedRowCountMap,
                        MutationPath.root(deletedType)
                    )
                )
            }
        }
        return contexts
    }

    private fun associationCleanup(): AssociationCleanup =
        associationCleanup(null, false)

    private fun associationCleanup(
        stageType: ImmutableType?,
        declaredOnly: Boolean
    ): AssociationCleanup {
        val disconnectingType = if (ctx.isLogicalDeleted()) {
            DisconnectingType.LOGICAL_DELETE
        } else {
            DisconnectingType.PHYSICAL_DELETE
        }
        val middleOperators = ArrayList<MiddleTableOperator>()
        val childOperators = ArrayList<ChildTableOperator>()
        val handledMiddleProps = HashSet<ImmutableProp>()
        val handledMiddleBackProps = HashSet<ImmutableProp>()
        val handledChildBackProps = HashSet<ImmutableProp>()
        for (cleanupCtx in associationCleanupContexts(stageType)) {
            val saveCtx = SaveContext(
                saveOptions(),
                cleanupCtx.con,
                cleanupCtx.path.type,
                null,
                cleanupCtx.trigger,
                cleanupCtx.affectedRowCountMap
            )
            middleOperators.addAll(
                AbstractAssociationOperator.createMiddleTableOperators(
                    cleanupCtx.options.sqlClient,
                    cleanupCtx.path,
                    disconnectingType,
                    Function { prop ->
                        if (handledMiddleProps.add(prop)) {
                            MiddleTableOperator(saveCtx.prop(prop), cleanupCtx.isLogicalDeleted())
                        } else {
                            null
                        }
                    },
                    Function { backProp ->
                        if (handledMiddleBackProps.add(backProp)) {
                            MiddleTableOperator(saveCtx.backProp(backProp), cleanupCtx.isLogicalDeleted())
                        } else {
                            null
                        }
                    },
                    Predicate { prop ->
                        !declaredOnly || isPropAvailableInTable(prop, cleanupCtx.path.type)
                    },
                    Predicate { backProp ->
                        !declaredOnly || isBackPropOwnedByStage(backProp, cleanupCtx.path.type)
                    }
                )
            )
            childOperators.addAll(
                AbstractAssociationOperator.createSubOperators(
                    cleanupCtx.options.sqlClient,
                    cleanupCtx.path,
                    disconnectingType,
                    Function { backProp ->
                        if (handledChildBackProps.add(backProp)) {
                            ChildTableOperator(cleanupCtx.backPropOf(backProp), false)
                        } else {
                            null
                        }
                    },
                    Predicate { backProp ->
                        !declaredOnly || isBackPropOwnedByStage(backProp, cleanupCtx.path.type)
                    }
                )
            )
        }
        return AssociationCleanup(middleOperators, childOperators)
    }

    private fun associationCleanupContexts(stageType: ImmutableType?): List<DeleteContext> {
        if (stageType != null) {
            return Collections.singletonList(
                DeleteContext(
                    ctx.options,
                    ctx.con,
                    ctx.trigger,
                    ctx.affectedRowCountMap,
                    MutationPath.root(stageType)
                )
            )
        }
        return associationCleanupContexts()
    }

    private fun isJoinedTypeBranchCleanupRequired(
        inheritanceInfo: InheritanceInfo,
        deletedTypes: Collection<ImmutableType>
    ): Boolean {
        if (ctx.isLogicalDeleted() ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.joinedTableDissociateAction != JoinedTableDissociateAction.DELETE
        ) {
            return false
        }
        val rootType = inheritanceInfo.rootType
        for (deletedType in deletedTypes) {
            if (InheritanceMutationUtils.joinedTableTypes(rootType, deletedType).isNotEmpty()) {
                return true
            }
        }
        return false
    }

    private fun resolveAcceptedTargets(
        ids: Collection<Any?>,
        rowMap: Map<Any?, ImmutableSpi>?,
        inheritanceInfo: InheritanceInfo,
        deletedTypes: Collection<ImmutableType>
    ): AcceptedTargets {
        if (ids.isEmpty()) {
            return AcceptedTargets.EMPTY
        }
        if (rowMap != null) {
            return AcceptedTargets.ofRows(rowMap, deletedTypes)
        }
        val rootType = inheritanceInfo.rootType
        val query = MutableRootQueryImpl<Table<*>>(
            ctx.options.sqlClient,
            rootType,
            ExecutionPurpose.command(QueryReason.RESOLVE_ACCEPTED_INHERITANCE_DELETE_TARGETS),
            FilterLevel.IGNORE_ALL
        )
        val table: Table<ImmutableSpi> = query.getTable<Table<ImmutableSpi>>()
        val idExpr: PropExpression<Any?> = table.get<Any?>(rootType.idProp!!.name)
        if (ids.size == 1) {
            query.where(idExpr.eq(ids.iterator().next()))
        } else {
            query.where(idExpr.`in`(ids))
        }
        addDiscriminatorPredicate(query, table, inheritanceInfo, deletedTypes)
        if (deletedTypes.size == 1) {
            val acceptedIdQuery: ConfigurableRootQuery<*, Any?> = query.select<Any?>(idExpr)
            return AcceptedTargets.ofType(
                acceptedIdQuery.execute(ctx.con),
                deletedTypes.iterator().next()
            )
        }
        val discriminatorExpr: PropExpression<Any?> =
            table.get<Any?>(inheritanceInfo.discriminatorProp.name)
        val acceptedTargetQuery: ConfigurableRootQuery<*, Tuple2<Any?, Any?>> =
            query.select<Any?, Any?>(idExpr, discriminatorExpr)
        val discriminatorTypeMap = inheritanceInfo.discriminatorTypeMap
        val typeById = LinkedHashMap<Any?, ImmutableType>()
        for (tuple in acceptedTargetQuery.execute(ctx.con)) {
            val type = discriminatorTypeMap[tuple._2]
            if (type == null) {
                throw ExecutionException(
                    "Cannot delete inheritance rows, the discriminator value \"" +
                        tuple._2 +
                        "\" is not mapped by \"" +
                        rootType +
                        "\""
                )
            }
            typeById[tuple._1] = type
        }
        return AcceptedTargets.ofTypeById(ids, typeById, deletedTypes)
    }

    private fun disconnectAcceptedTargets(
        acceptedTargets: AcceptedTargets,
        inheritanceInfo: InheritanceInfo
    ) {
        val ids = acceptedTargets.ids()
        if (ids.isEmpty()) {
            return
        }
        val rootType = inheritanceInfo.rootType
        associationCleanup(rootType, true).disconnect(ids)
        var stageIdMap: Map<ImmutableType, Set<Any?>> =
            acceptedTargets.joinedTypeBranchTableIdMap(
                rootType,
                ctx.options.sqlClient.metadataStrategy
            )
        if (stageIdMap.isEmpty()) {
            stageIdMap = acceptedTargets.typeIdMapForNonRoot(rootType)
        }
        for ((type, typeIds) in stageIdMap) {
            associationCleanup(type, true).disconnect(typeIds)
        }
    }

    private fun executeImpl(
        ids: Collection<Any?>,
        rowMap: Map<Any?, ImmutableSpi>?,
        joinedTypeBranchTableIdMap: Map<ImmutableType, Set<Any?>>?,
        exceptionTranslator: ExceptionTranslator<*>?
    ): Int =
        delete(
            ctx.options.sqlClient,
            ctx.con,
            ctx.path.type,
            ids,
            rowMap,
            ctx.trigger,
            ctx.isLogicalDeleted(),
            ctx.options.typeMatchMode,
            joinedTypeBranchTableIdMap,
            exceptionTranslator
        )

    private fun saveOptions(): SaveOptions {
        val options = ctx.options
        return object : SaveOptions {
            override val sqlClient: JSqlClientImplementor
                get() = options.sqlClient

            override val connection: Connection?
                get() = options.connection

            override val mode: SaveMode
                get() = SaveMode.UPSERT

            override fun getAssociatedMode(prop: ImmutableProp): AssociatedSaveMode =
                AssociatedSaveMode.REPLACE

            override val triggers: Triggers?
                get() = options.triggers

            override fun getKeyMatcher(type: ImmutableType): KeyMatcher =
                KeyMatcher.EMPTY

            override fun getUpsertMask(type: ImmutableType): UpsertMask<*>? =
                null

            override fun isTargetTransferable(prop: ImmutableProp): Boolean =
                false

            override val typeMatchMode: TypeMatchMode
                get() = TypeMatchMode.AUTO

            override fun getAssociatedTypeMatchMode(
                prop: ImmutableProp,
                targetType: ImmutableType
            ): TypeMatchMode = TypeMatchMode.AUTO

            override val isTypeChangeAllowed: Boolean
                get() = false

            override fun isAssociatedTypeChangeAllowed(
                prop: ImmutableProp,
                targetType: ImmutableType
            ): Boolean = false

            override val deleteMode: DeleteMode
                get() = options.mode

            override val maxCommandJoinCount: Int
                get() = options.maxCommandJoinCount

            override fun getDissociateAction(prop: ImmutableProp): DissociateAction =
                options.getDissociateAction(prop)

            override fun isPessimisticLocked(type: ImmutableType): Boolean =
                false

            override fun getUnloadedVersionBehavior(type: ImmutableType): UnloadedVersionBehavior =
                UnloadedVersionBehavior.IGNORE

            override fun getOptimisticLockCondition(type: ImmutableType): UpdateCondition<*, *>? =
                null

            override fun isAutoCheckingProp(prop: ImmutableProp): Boolean =
                false

            override fun isIdOnlyAsReference(prop: ImmutableProp?): Boolean =
                true

            override fun isKeyOnlyAsReference(prop: ImmutableProp?): Boolean =
                false

            override val isBatchForbidden: Boolean
                get() = false

            override val isSaveReturningEnabled: Boolean
                get() = false

            override val isSaveResultReadsAllProperties: Boolean
                get() = false

            override val isConstraintViolationTranslatable: Boolean
                get() = sqlClient.isConstraintViolationTranslatable

            override val exceptionTranslator: ExceptionTranslator<Exception>?
                get() = options.sqlClient.exceptionTranslator

            override val isTransactionRequired: Boolean
                get() = options.isTransactionRequired

            override val isDissociationLogicalDeleteEnabled: Boolean
                get() = false
        }
    }

    private class DeleteInput(
        val ids: Collection<Any?>,
        val rowMap: Map<Any?, ImmutableSpi>?
    )

    private class DeleteScope(
        val ids: Collection<Any?>,
        val rowMap: Map<Any?, ImmutableSpi>?,
        val acceptedTargets: AcceptedTargets?,
        val inheritanceInfo: InheritanceInfo?
    )

    private class AcceptedTargets private constructor(
        private val typeIdMap: Map<ImmutableType, Set<Any?>>
    ) {

        fun ids(): Set<Any?> {
            if (typeIdMap.isEmpty()) {
                return Collections.emptySet()
            }
            val ids = LinkedHashSet<Any?>()
            for (typeIds in typeIdMap.values) {
                ids.addAll(typeIds)
            }
            return ids
        }

        fun joinedTypeBranchTableIdMap(
            rootType: ImmutableType,
            strategy: MetadataStrategy
        ): Map<ImmutableType, Set<Any?>> {
            var tableIdMap: MutableMap<ImmutableType, MutableSet<Any?>> = LinkedHashMap()
            for ((type, ids) in typeIdMap) {
                for (tableType in InheritanceMutationUtils.joinedTableTypes(rootType, type)) {
                    tableIdMap.getOrPut(tableType) { LinkedHashSet() }.addAll(ids)
                }
            }
            if (tableIdMap.size > 1) {
                val entries = ArrayList(tableIdMap.entries)
                val comparator = InheritanceMutationUtils.joinedCleanupTableTypeComparator(strategy)
                entries.sortWith(Comparator { a, b -> comparator.compare(a.key, b.key) })
                val sorted = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
                for (e in entries) {
                    sorted[e.key] = e.value
                }
                tableIdMap = sorted
            }
            return tableIdMap
        }

        fun typeIdMapForNonRoot(rootType: ImmutableType): Map<ImmutableType, Set<Any?>> {
            val map = LinkedHashMap<ImmutableType, Set<Any?>>()
            for ((type, ids) in typeIdMap) {
                if (type !== rootType) {
                    map[type] = ids
                }
            }
            return map
        }

        companion object {
            @JvmField
            val EMPTY = AcceptedTargets(Collections.emptyMap<ImmutableType, Set<Any?>>())

            @JvmStatic
            fun ofType(
                ids: Collection<Any?>,
                type: ImmutableType
            ): AcceptedTargets {
                if (ids.isEmpty()) {
                    return EMPTY
                }
                val typeIdMap = LinkedHashMap<ImmutableType, Set<Any?>>()
                typeIdMap[type] = LinkedHashSet(ids)
                return AcceptedTargets(typeIdMap)
            }

            @JvmStatic
            fun ofRows(
                rowMap: Map<Any?, ImmutableSpi>,
                deletedTypes: Collection<ImmutableType>
            ): AcceptedTargets {
                val deletedTypeSet = HashSet(deletedTypes)
                val typeIdMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
                for ((id, row) in rowMap) {
                    val type = row.__type()
                    if (deletedTypeSet.contains(type)) {
                        typeIdMap.getOrPut(type) { LinkedHashSet() }.add(id)
                    }
                }
                return if (typeIdMap.isEmpty()) EMPTY else AcceptedTargets(typeIdMap)
            }

            @JvmStatic
            fun ofTypeById(
                ids: Collection<Any?>,
                typeById: Map<Any?, ImmutableType>,
                deletedTypes: Collection<ImmutableType>
            ): AcceptedTargets {
                val deletedTypeSet = HashSet(deletedTypes)
                val typeIdMap = LinkedHashMap<ImmutableType, MutableSet<Any?>>()
                for (id in ids) {
                    val type = typeById[id]
                    if (type != null && deletedTypeSet.contains(type)) {
                        typeIdMap.getOrPut(type) { LinkedHashSet() }.add(id)
                    }
                }
                return if (typeIdMap.isEmpty()) EMPTY else AcceptedTargets(typeIdMap)
            }
        }
    }

    private class AssociationCleanup(
        private val middleOperators: List<MiddleTableOperator>,
        private val childOperators: List<ChildTableOperator>
    ) {

        fun isEmpty(): Boolean =
            middleOperators.isEmpty() && childOperators.isEmpty()

        fun disconnect(ids: Collection<Any?>) {
            for (middleOperator in middleOperators) {
                middleOperator.disconnect(ids)
            }
            for (childOperator in childOperators) {
                childOperator.disconnect(ids)
            }
        }
    }

    companion object {

        @JvmStatic
        fun fireEvent(
            row: ImmutableSpi,
            prop: ImmutableProp?,
            value: Any?,
            trigger: MutationTrigger
        ) {
            if (prop != null) {
                val newRow = Internal.produce(
                    row.__type(),
                    row,
                    DraftConsumer<Any> { draft ->
                        (draft as DraftSpi).__set(prop.id, value)
                    }
                ) as ImmutableSpi
                trigger.modifyEntityTable(row, newRow)
            } else {
                trigger.modifyEntityTable(row, null)
            }
        }

        private fun isBackPropOwnedByStage(
            backProp: ImmutableProp,
            stageType: ImmutableType
        ): Boolean = backProp.targetType === stageType

        private fun isPropAvailableInTable(
            prop: ImmutableProp,
            tableType: ImmutableType
        ): Boolean {
            val inheritanceInfo = tableType.inheritanceInfo
            return inheritanceInfo == null || inheritanceInfo.isPropAvailableInTable(prop, tableType)
        }

        private fun filterRowMap(
            rowMap: Map<Any?, ImmutableSpi>,
            acceptedIds: Set<Any?>
        ): Map<Any?, ImmutableSpi> {
            val filteredMap = LinkedHashMap<Any?, ImmutableSpi>(
                (acceptedIds.size * 4 + 2) / 3
            )
            for (id in acceptedIds) {
                val row = rowMap[id]
                if (row != null) {
                    filteredMap[id] = row
                }
            }
            return filteredMap
        }

        private fun delete(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            type: ImmutableType,
            ids: Collection<Any?>?,
            rowMap: Map<Any?, ImmutableSpi>?,
            trigger: MutationTrigger?,
            logicalDeleted: Boolean,
            typeMatchMode: TypeMatchMode,
            joinedTypeBranchTableIdMap: Map<ImmutableType, Set<Any?>>?,
            exceptionTranslator: ExceptionTranslator<*>?
        ): Int {
            val info = if (logicalDeleted) type.logicalDeletedInfo else null
            val generator: LogicalDeletedValueGenerator<*>? =
                sqlClient.generatorContext.getLogicalDeletedValueGenerator(info)
            if (trigger != null) {
                return deleteWithTrigger(
                    sqlClient,
                    con,
                    type,
                    ids,
                    rowMap,
                    trigger,
                    info,
                    generator?.generate(),
                    typeMatchMode,
                    joinedTypeBranchTableIdMap,
                    exceptionTranslator
                )
            }
            return deleteWithoutTrigger(
                sqlClient,
                con,
                type,
                if (ids != null) ids else rowMap!!.keys,
                info,
                generator?.generate(),
                typeMatchMode,
                joinedTypeBranchTableIdMap,
                exceptionTranslator
            )
        }

        private fun deleteWithTrigger(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            type: ImmutableType,
            ids: Collection<Any?>?,
            rowMap0: Map<Any?, ImmutableSpi>?,
            trigger: MutationTrigger,
            info: LogicalDeletedInfo?,
            generatedValue: Any?,
            typeMatchMode: TypeMatchMode,
            joinedTypeBranchTableIdMap: Map<ImmutableType, Set<Any?>>?,
            exceptionTranslator: ExceptionTranslator<*>?
        ): Int {
            var rowMap = rowMap0
            val inheritanceInfo = type.inheritanceInfo
            val deletedTypes = InheritanceMutationUtils.deletedTypes(
                inheritanceInfo,
                type,
                typeMatchMode
            )
            if (rowMap == null) {
                val q = MutableRootQueryImpl<Table<*>>(
                    sqlClient,
                    type,
                    ExecutionPurpose.command(QueryReason.TRIGGER),
                    if (info != null) FilterLevel.IGNORE_USER_FILTERS else FilterLevel.IGNORE_ALL
                )
                val t: Table<ImmutableSpi> = q.getTable<Table<ImmutableSpi>>()
                q.where(t.get<Any?>(type.idProp!!.name).`in`(ids!!))
                addDiscriminatorPredicate(q, t, inheritanceInfo, deletedTypes)
                val rows: List<ImmutableSpi> = q.select<ImmutableSpi>(t).execute(con)
                val map = LinkedHashMap<Any?, ImmutableSpi>((rows.size * 4 + 2) / 3)
                val idPropId: PropId = type.idProp!!.id
                for (row in rows) {
                    map[row.__get(idPropId)] = row
                }
                rowMap = map
            }
            if (rowMap.isEmpty()) {
                return 0
            }
            for (row in rowMap.values) {
                if (info != null) {
                    fireEvent(row, info.prop, generatedValue, trigger)
                } else {
                    fireEvent(row, null, null, trigger)
                }
            }
            return deleteWithoutTrigger(
                sqlClient,
                con,
                type,
                rowMap.keys,
                info,
                generatedValue,
                typeMatchMode,
                joinedTypeBranchTableIdMap,
                exceptionTranslator
            )
        }

        private fun deleteWithoutTrigger(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            type: ImmutableType,
            ids: Collection<Any?>,
            info: LogicalDeletedInfo?,
            generatedDeletedValue: Any?,
            typeMatchMode: TypeMatchMode,
            joinedTypeBranchTableIdMapArg: Map<ImmutableType, Set<Any?>>?,
            exceptionTranslator: ExceptionTranslator<*>?
        ): Int {
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo != null) {
                val rootType = inheritanceInfo.rootType
                val deletedTypes = InheritanceMutationUtils.deletedTypes(
                    inheritanceInfo,
                    type,
                    typeMatchMode
                )
                if (info != null) {
                    return deleteFromSingleTable(
                        sqlClient,
                        con,
                        rootType,
                        deletedTypes,
                        ids,
                        info,
                        generatedDeletedValue,
                        exceptionTranslator
                    )
                }
                if (inheritanceInfo.strategy == InheritanceType.JOINED &&
                    inheritanceInfo.joinedTableDissociateAction == JoinedTableDissociateAction.DELETE
                ) {
                    deleteJoinedTypeBranchTables(
                        sqlClient,
                        con,
                        joinedTypeBranchTableIdMapArg
                            ?: joinedTypeBranchTableIdMap(
                                rootType,
                                deletedTypes,
                                ids,
                                sqlClient.metadataStrategy
                            ),
                        exceptionTranslator
                    )
                }
                return deleteFromSingleTable(
                    sqlClient,
                    con,
                    rootType,
                    deletedTypes,
                    ids,
                    null,
                    null,
                    exceptionTranslator
                )
            }
            return deleteFromSingleTable(
                sqlClient,
                con,
                type,
                Collections.singleton(type),
                ids,
                info,
                generatedDeletedValue,
                exceptionTranslator
            )
        }

        private fun deleteFromSingleTable(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            tableType: ImmutableType,
            deletedTypes: Collection<ImmutableType>,
            ids: Collection<Any?>,
            info: LogicalDeletedInfo?,
            generatedDeletedValue: Any?,
            exceptionTranslator: ExceptionTranslator<*>?
        ): Int {
            val builder = SqlBuilder(AstContext(sqlClient))
            if (info != null) {
                builder.sql("update ")
                    .sql(tableType.getTableName(sqlClient.metadataStrategy))
                    .sql(" set ")
                    .sql(info.prop.getStorage<SingleColumn>(sqlClient.metadataStrategy).name)
                    .sql(" = ")
                if (generatedDeletedValue != null) {
                    builder.rawVariable(Variables.process(generatedDeletedValue, info.prop, sqlClient))
                } else {
                    builder.sql("null")
                }
            } else {
                builder.sql("delete from ")
                    .sql(tableType.getTableName(sqlClient.metadataStrategy))
            }
            builder.sql(" where ")
            ComparisonPredicates.renderIn(
                false,
                ValueGetter.valueGetters(sqlClient, tableType.idProp!!),
                ids,
                builder
            )
            InheritanceMutationUtils.renderDiscriminatorPredicate(builder, tableType, deletedTypes)
            return execute(sqlClient, con, builder, exceptionTranslator)
        }

        private fun deleteJoinedTypeBranchTables(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            tableIdMap: Map<ImmutableType, Set<Any?>>,
            exceptionTranslator: ExceptionTranslator<*>?
        ) {
            for ((tableType, ids) in tableIdMap) {
                val builder = SqlBuilder(AstContext(sqlClient))
                builder.sql("delete from ")
                    .sql(tableType.getTableName(sqlClient.metadataStrategy))
                    .sql(" where ")
                ComparisonPredicates.renderIn(
                    false,
                    ValueGetter.valueGetters(sqlClient, tableType.idProp!!),
                    ids,
                    builder
                )
                execute(sqlClient, con, builder, exceptionTranslator)
            }
        }

        private fun joinedTypeBranchTableIdMap(
            rootType: ImmutableType,
            deletedTypes: Collection<ImmutableType>,
            ids: Collection<Any?>,
            strategy: MetadataStrategy
        ): Map<ImmutableType, Set<Any?>> {
            val idSet: Set<Any?> =
                if (ids is Set<*>) ids as Set<Any?> else LinkedHashSet(ids)
            val tableIdMap = LinkedHashMap<ImmutableType, Set<Any?>>()
            val tableTypeSet = LinkedHashSet<ImmutableType>()
            for (deletedType in deletedTypes) {
                tableTypeSet.addAll(InheritanceMutationUtils.joinedTableTypes(rootType, deletedType))
            }
            val tableTypes = ArrayList(tableTypeSet)
            tableTypes.sortWith(InheritanceMutationUtils.joinedCleanupTableTypeComparator(strategy))
            for (tableType in tableTypes) {
                tableIdMap[tableType] = idSet
            }
            return tableIdMap
        }

        private fun addDiscriminatorPredicate(
            query: MutableRootQueryImpl<Table<*>>,
            table: Table<ImmutableSpi>,
            inheritanceInfo: InheritanceInfo?,
            deletedTypes: Collection<ImmutableType>
        ) {
            if (inheritanceInfo == null) {
                return
            }
            val values = InheritanceMutationUtils.discriminatorValues(inheritanceInfo, deletedTypes)
            if (values.isEmpty()) {
                return
            }
            val expr: PropExpression<Any?> =
                table.get<Any?>(inheritanceInfo.discriminatorProp.name)
            query.where(
                if (values.size == 1) expr.eq(values[0]) else expr.`in`(values)
            )
        }

        private fun execute(
            sqlClient: JSqlClientImplementor,
            con: Connection,
            builder: SqlBuilder,
            exceptionTranslator: ExceptionTranslator<*>?
        ): Int {
            val tuple: Tuple3<String, List<Any?>, List<Int>?> = builder.build()
            val args = Executor.Args<Int>(
                sqlClient,
                con,
                tuple._1,
                tuple._2,
                tuple._3,
                ExecutionPurpose.command(QueryReason.NONE),
                exceptionTranslator,
                null,
                SqlFunction<PreparedStatement, Int> { stmt, _ -> stmt.executeUpdate() }
            )
            return sqlClient.executor.execute(args)
        }
    }
}
