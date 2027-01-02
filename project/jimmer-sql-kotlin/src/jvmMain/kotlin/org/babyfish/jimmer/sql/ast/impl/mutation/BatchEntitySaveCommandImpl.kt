package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.Cfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ConnectionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ConstraintViolationTranslatableCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DeleteModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DissociationActionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DissociationLogicalDeleteEnabledCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DumbBatchAcceptableCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.MaxCommandJoinCountCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.RootCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.SaveResultReadsAllPropertiesCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.SaveReturningEnabledCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TransactionRequiredCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TypeMatchModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.AssociatedModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.AssociatedTypeChangeAllowedCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.AssociatedTypeMatchModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.AssignmentCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.ColumnAssignmentCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.ExceptionTranslatorCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.ExactConflictTargetRequiredCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.ForceMatchedUpdateCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.IdOnlyAsReferenceCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.IdOnlyAutoCheckingCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.KeyGroupsCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.KeyOnlyAsReferenceCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.MatchByKeyCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.ModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.OptimisticLockConditionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.PessimisticLockCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.TargetTransferModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.TypeChangeAllowedCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.UpdateWhereCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.UpsertMaskCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractEntitySaveCommandImpl.VersionModeCfg
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.BatchEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.mutation.VersionMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet

open class BatchEntitySaveCommandImpl<E : Any> :
    AbstractEntitySaveCommandImpl,
    BatchEntitySaveCommand<E> {

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        entities: Iterable<@JvmSuppressWildcards E>
    ) : super(initialCfg(sqlClient, con, entities))

    private constructor(cfg: Cfg) : super(cfg)

    override fun setMode(mode: SaveMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ModeCfg(cfg, mode))

    override fun setVersionMode(mode: VersionMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(VersionModeCfg(cfg, mode))

    override fun setAssociatedModeAll(mode: AssociatedSaveMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedModeCfg(cfg, mode))

    override fun setAssociatedMode(
        prop: ImmutableProp,
        mode: AssociatedSaveMode
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedModeCfg(cfg, prop, mode))

    override fun matchByKey(): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(MatchByKeyCfg(cfg))

    override fun setKeyProps(
        group: String,
        vararg props: ImmutableProp
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(KeyGroupsCfg(cfg, group, props.asList()))

    override fun forbidUpdate(): BatchEntitySaveCommand<E> {
        val rootCfg = cfg.`as`(RootCfg::class.java)
        assert(rootCfg != null)
        var newCfg: Cfg = cfg
        val types = LinkedHashSet<ImmutableType>()
        for (entity in rootCfg!!.argument as Iterable<*>) {
            types.add((entity as ImmutableSpi).__type())
        }
        for (type in types) {
            newCfg = AbstractEntitySaveCommandImpl.addForbiddenUpdateMask(newCfg, type)
        }
        return BatchEntitySaveCommandImpl<E>(newCfg)
    }

    override fun setUpsertMask(mask: UpsertMask<*>): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(UpsertMaskCfg(cfg, mask))

    override fun setForceMatchedUpdate(): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ForceMatchedUpdateCfg(cfg))

    override fun setExactConflictTargetRequired(byKey: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ExactConflictTargetRequiredCfg(cfg, byKey))

    override fun <X, T : Table<X>, V> set(
        tableType: Class<T>,
        prop: TypedProp.Scalar<X, V>,
        expression: SaveAssignmentExpression<X, T, V>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(
            AssignmentCfg(cfg, prop.unwrap(), ImmutableType.get(tableType), expression)
        )

    override fun setEntityAssignment(
        prop: ImmutableProp,
        expression: SaveAssignmentExpression<*, *, *>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(
            AssignmentCfg(cfg, prop, prop.declaringType, expression)
        )

    override fun setEntityAssignment(
        target: PropertyGetter,
        expression: SaveAssignmentExpression<*, *, *>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ColumnAssignmentCfg(cfg, target, expression))

    override fun <X, T : Table<X>> setUpdateWhere(
        tableType: Class<T>,
        condition: UpdateCondition<X, T>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(
            UpdateWhereCfg(cfg, ImmutableType.get(tableType), condition)
        )

    override fun setEntityUpdateWhere(
        type: ImmutableType,
        condition: UpdateCondition<*, *>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(UpdateWhereCfg(cfg, type, condition))

    override fun setAutoIdOnlyTargetCheckingAll(): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(IdOnlyAutoCheckingCfg(cfg, true))

    override fun setAutoIdOnlyTargetChecking(
        prop: ImmutableProp,
        checking: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(IdOnlyAutoCheckingCfg(cfg, prop, checking))

    override fun setIdOnlyAsReferenceAll(asReference: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(IdOnlyAsReferenceCfg(cfg, asReference))

    override fun setIdOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(IdOnlyAsReferenceCfg(cfg, prop, asReference))

    override fun setKeyOnlyAsReferenceAll(): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(KeyOnlyAsReferenceCfg(cfg, true))

    override fun setKeyOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(KeyOnlyAsReferenceCfg(cfg, prop, asReference))

    override fun setDissociateAction(
        prop: ImmutableProp,
        dissociateAction: DissociateAction
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(DissociationActionCfg(cfg, prop, dissociateAction))

    override fun setTargetTransferMode(
        prop: ImmutableProp,
        mode: TargetTransferMode
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(TargetTransferModeCfg(cfg, prop, mode))

    override fun setTargetTransferModeAll(mode: TargetTransferMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(TargetTransferModeCfg(cfg, mode))

    override fun setPessimisticLock(
        entityType: Class<*>,
        lock: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(PessimisticLockCfg(cfg, entityType, lock))

    override fun setPessimisticLockAll(): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(PessimisticLockCfg(cfg, true))

    @Suppress("UNCHECKED_CAST")
    override fun <T : Table<E>> setOptimisticLock(
        tableType: Class<T>,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(
            OptimisticLockConditionCfg(
                cfg,
                ImmutableType.get(tableType),
                behavior,
                condition as UpdateCondition<Any, Table<Any>>
            )
        )

    override fun setEntityOptimisticLock(
        type: ImmutableType,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<Any, Table<Any>>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(
            OptimisticLockConditionCfg(cfg, type, behavior, condition)
        )

    override fun setDeleteMode(mode: DeleteMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(DeleteModeCfg(cfg, mode))

    override fun setTypeMatchMode(mode: TypeMatchMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(TypeMatchModeCfg(cfg, mode))

    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeMatchModeCfg(cfg, mode))

    override fun setAssociatedTypeMatchMode(
        entityType: Class<*>,
        mode: TypeMatchMode
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeMatchModeCfg(cfg, entityType, mode))

    override fun setAssociatedTypeMatchMode(
        prop: ImmutableProp,
        mode: TypeMatchMode
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeMatchModeCfg(cfg, prop, mode))

    override fun setTypeChangeAllowed(allowed: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(TypeChangeAllowedCfg(cfg, allowed))

    override fun setAssociatedTypeChangeAllowedAll(allowed: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeChangeAllowedCfg(cfg, allowed))

    override fun setAssociatedTypeChangeAllowed(
        entityType: Class<*>,
        allowed: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeChangeAllowedCfg(cfg, entityType, allowed))

    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp,
        allowed: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(AssociatedTypeChangeAllowedCfg(cfg, prop, allowed))

    override fun setMaxCommandJoinCount(count: Int): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(MaxCommandJoinCountCfg(cfg, count))

    override fun setDumbBatchAcceptable(acceptable: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(DumbBatchAcceptableCfg(cfg, acceptable))

    override fun setSaveReturningEnabled(enabled: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(SaveReturningEnabledCfg(cfg, enabled))

    override fun setSaveResultReadsAllProperties(
        readsAllProperties: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(SaveResultReadsAllPropertiesCfg(cfg, readsAllProperties))

    override fun setConstraintViolationTranslatable(
        transferable: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ConstraintViolationTranslatableCfg(cfg, transferable))

    override fun addExceptionTranslator(
        translator: ExceptionTranslator<*>
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(ExceptionTranslatorCfg(cfg, translator))

    override fun setTransactionRequired(required: Boolean): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(TransactionRequiredCfg(cfg, required))

    override fun setDissociationLogicalDeleteEnabled(
        enabled: Boolean
    ): BatchEntitySaveCommand<E> =
        BatchEntitySaveCommandImpl<E>(DissociationLogicalDeleteEnabledCfg(cfg, enabled))

    override fun execute(con: Connection?, fetcher: Fetcher<E>?): BatchSaveResult<E> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()
        val entities = entities<E>(options)
        if (entities.isEmpty()) {
            return BatchSaveResult(Collections.emptyMap(), Collections.emptyList())
        }
        return options.sqlClient
            .connectionManager
            .execute(con ?: options.connection) { c -> executeImpl(c, fetcher) }
    }

    override fun <V : View<E>> execute(
        con: Connection?,
        viewType: Class<V>
    ): BatchSaveResult.View<E, V> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        val entities = entities<E>(options)
        if (entities.isEmpty()) {
            return BatchSaveResult<E>(
                Collections.emptyMap(),
                Collections.emptyList()
            ).toView(metadata.getConverter())
        }
        val result = options.sqlClient
            .connectionManager
            .execute(con ?: options.connection) { c ->
                executeImpl(c, metadata.getFetcher())
            }
        return result.toView(metadata.getConverter())
    }

    private fun executeImpl(con: Connection, fetcher: Fetcher<E>?): BatchSaveResult<E> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()
        if (options.isTransactionRequired) {
            Executor.validateMutationConnection(con)
        }
        val entities = entities<E>(options)
        val groupMap = typeGroupMap(entities, fetcher)
        if (groupMap.size == 1) {
            val type = groupMap.values.iterator().next().type
            val saver = Saver(
                options,
                con,
                type,
                fetcher
            )
            return saver.saveAll(entities)
        }
        val joinedInsertRootType = joinedInsertRootType(options, groupMap)
        if (joinedInsertRootType != null) {
            val saver = Saver(
                options,
                con,
                joinedInsertRootType,
                fetcher
            )
            return saver.saveAllJoinedInsert(entities)
        }
        val joinedMixedRootType = joinedMixedRootType(options, groupMap)
        if (joinedMixedRootType != null) {
            return JoinedMixedSave(
                SaveContext(
                    options,
                    con,
                    joinedMixedRootType,
                    fetcher
                )
            ).saveAll(entities)
        }
        val trigger: MutationTrigger? = if (options.triggers != null) MutationTrigger() else null
        val affectedRowCountMap = LinkedHashMap<AffectedTable, Int>()
        val items = ArrayList<BatchSaveResult.Item<E>?>(
            Collections.nCopies(entities.size, null)
        )
        for (group in groupMap.values) {
            val saver = Saver(
                SaveContext(
                    options,
                    con,
                    group.type,
                    fetcher,
                    trigger,
                    affectedRowCountMap
                )
            )
            val result = saver.saveAll(group.entities, false)
            for (i in group.indexes.indices) {
                items[group.indexes[i]] = result.items[i]
            }
        }
        if (trigger != null) {
            trigger.submit(options.sqlClient, con)
        }
        @Suppress("UNCHECKED_CAST")
        return BatchSaveResult(
            affectedRowCountMap,
            items as List<BatchSaveResult.Item<E>>
        )
    }

    private fun joinedInsertRootType(
        options: AbstractEntitySaveCommandImpl.OptionsImpl,
        groupMap: Map<ImmutableType, TypeGroup<E>>
    ): ImmutableType? {
        if (options.mode != SaveMode.INSERT_ONLY) {
            return null
        }
        var rootType: ImmutableType? = null
        for (type in groupMap.keys) {
            val inheritanceInfo: InheritanceInfo = type.inheritanceInfo
                ?: return null
            if (inheritanceInfo.strategy != InheritanceType.JOINED) {
                return null
            }
            if (rootType == null) {
                rootType = inheritanceInfo.rootType
            } else if (rootType !== inheritanceInfo.rootType) {
                return null
            }
        }
        return rootType
    }

    private fun joinedMixedRootType(
        options: AbstractEntitySaveCommandImpl.OptionsImpl,
        groupMap: Map<ImmutableType, TypeGroup<E>>
    ): ImmutableType? {
        if (options.mode == SaveMode.INSERT_ONLY ||
            options.mode == SaveMode.NON_IDEMPOTENT_UPSERT ||
            options.isBatchForbidden ||
            options.triggers != null ||
            options.sqlClient.dialect.isBatchDumb()
        ) {
            return null
        }
        var rootType: ImmutableType? = null
        for (type in groupMap.keys) {
            val inheritanceInfo: InheritanceInfo = type.inheritanceInfo
                ?: return null
            if (inheritanceInfo.strategy != InheritanceType.JOINED) {
                return null
            }
            if (options.isTypeChangeAllowed(type)) {
                return null
            }
            if (rootType == null) {
                rootType = inheritanceInfo.rootType
            } else if (rootType !== inheritanceInfo.rootType) {
                return null
            }
        }
        return rootType
    }

    private fun typeGroupMap(
        entities: Collection<E>,
        fetcher: Fetcher<E>?
    ): Map<ImmutableType, TypeGroup<E>> {
        val groupMap = LinkedHashMap<ImmutableType, TypeGroup<E>>()
        var index = 0
        for (entity in entities) {
            val type = (entity as ImmutableSpi).__type()
            validateFetcherType(fetcher, type)
            groupMap.computeIfAbsent(type) { TypeGroup<E>(type) }.add(index++, entity)
        }
        return groupMap
    }

    private class TypeGroup<T : Any>(
        @JvmField val type: ImmutableType
    ) {

        @JvmField
        val indexes: MutableList<Int> = ArrayList()

        @JvmField
        val entities: MutableList<T> = ArrayList()

        fun add(index: Int, entity: T) {
            indexes.add(index)
            entities.add(entity)
        }
    }
}

private fun familyTypeOf(type: ImmutableType): ImmutableType {
    val rootType = type.inheritanceRoot
    return rootType ?: type
}

private fun initialCfg(
    sqlClient: JSqlClientImplementor,
    con: Connection?,
    entities: Iterable<*>
): Cfg {
    var type: ImmutableType? = null
    var familyType: ImmutableType? = null
    for (entity in entities) {
        if (entity !is ImmutableSpi) {
            throw IllegalArgumentException(
                "All the elements of entities must be immutable object"
            )
        }
        if (!entity.__type().isEntity) {
            throw IllegalArgumentException(
                "All the elements must be entity object"
            )
        }
        if (entity is DraftSpi) {
            throw IllegalArgumentException("Each element of entity cannot be draft object")
        }
        val entityType = entity.__type()
        val entityFamilyType = familyTypeOf(entityType)
        if (type != null && entityType !== type && entityFamilyType !== familyType) {
            throw IllegalArgumentException(
                "All the elements of entities must belong to same immutable type " +
                    "or same inheritance hierarchy"
            )
        }
        type = entityType
        familyType = entityFamilyType
    }
    var cfg: Cfg = RootCfg(sqlClient, entities)
    if (con != null) {
        cfg = ConnectionCfg(cfg, con)
    }
    return cfg
}

@Suppress("UNCHECKED_CAST")
private fun <E : Any> entities(options: AbstractEntitySaveCommandImpl.OptionsImpl): Collection<E> {
    val iterable = options.getArument<Iterable<E>>()
    if (iterable is Collection<*>) {
        return iterable as Collection<E>
    }
    val list = ArrayList<E>()
    for (e in iterable) {
        list.add(e)
    }
    return list
}

private fun validateFetcherType(fetcher: Fetcher<*>?, type: ImmutableType) {
    if (fetcher == null) {
        return
    }
    val fetcherType = fetcher.immutableType
    if (!fetcherType.isAssignableFrom(type)) {
        throw IllegalArgumentException(
            "The fetcher type \"" +
                fetcherType +
                "\" cannot fetch immutable type \"" +
                type +
                "\""
        )
    }
}
