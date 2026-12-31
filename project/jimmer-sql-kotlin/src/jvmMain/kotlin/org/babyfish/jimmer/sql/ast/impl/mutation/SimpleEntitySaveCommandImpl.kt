package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.SimpleEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.SimpleSaveResult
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

open class SimpleEntitySaveCommandImpl<E : Any> :
    AbstractEntitySaveCommandImpl,
    SimpleEntitySaveCommand<E> {

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        entity: E?
    ) : super(initialSaveCfg(sqlClient, con, entity))

    private constructor(cfg: AbstractCommandImpl.Cfg) : super(cfg)

    override fun setMode(mode: SaveMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.ModeCfg(cfg, mode))

    override fun setVersionMode(mode: VersionMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.VersionModeCfg(cfg, mode))

    override fun setAssociatedModeAll(mode: AssociatedSaveMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.AssociatedModeCfg(cfg, mode))

    override fun setAssociatedMode(
        prop: ImmutableProp,
        mode: AssociatedSaveMode
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedModeCfg(cfg, prop, mode)
        )

    override fun matchByKey(): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.MatchByKeyCfg(cfg))

    override fun setKeyProps(
        group: String,
        vararg props: ImmutableProp
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.KeyGroupsCfg(cfg, group, props.asList())
        )

    override fun forbidUpdate(): SimpleEntitySaveCommand<E> {
        val rootCfg = cfg.`as`(AbstractCommandImpl.RootCfg::class.java)
        assert(rootCfg != null)
        return SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.addForbiddenUpdateMask(
                cfg,
                (rootCfg!!.argument as ImmutableSpi).__type()
            )
        )
    }

    override fun setUpsertMask(mask: UpsertMask<*>): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.UpsertMaskCfg(cfg, mask))

    override fun setForceMatchedUpdate(): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractEntitySaveCommandImpl.ForceMatchedUpdateCfg(cfg))

    override fun setExactConflictTargetRequired(byKey: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.ExactConflictTargetRequiredCfg(cfg, byKey)
        )

    override fun <X, T : Table<X>, V> set(
        tableType: Class<T>,
        prop: TypedProp.Scalar<X, V>,
        expression: SaveAssignmentExpression<X, T, V>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssignmentCfg(
                cfg,
                prop.unwrap(),
                ImmutableType.get(tableType),
                expression
            )
        )

    override fun setEntityAssignment(
        prop: ImmutableProp,
        expression: SaveAssignmentExpression<*, *, *>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssignmentCfg(
                cfg,
                prop,
                prop.declaringType,
                expression
            )
        )

    override fun setEntityAssignment(
        target: PropertyGetter,
        expression: SaveAssignmentExpression<*, *, *>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.ColumnAssignmentCfg(cfg, target, expression)
        )

    override fun <X, T : Table<X>> setUpdateWhere(
        tableType: Class<T>,
        condition: UpdateCondition<X, T>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.UpdateWhereCfg(
                cfg,
                ImmutableType.get(tableType),
                condition
            )
        )

    override fun setEntityUpdateWhere(
        type: ImmutableType,
        condition: UpdateCondition<*, *>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.UpdateWhereCfg(cfg, type, condition)
        )

    override fun setAutoIdOnlyTargetCheckingAll(): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.IdOnlyAutoCheckingCfg(cfg, true)
        )

    override fun setAutoIdOnlyTargetChecking(
        prop: ImmutableProp,
        checking: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.IdOnlyAutoCheckingCfg(cfg, prop, checking)
        )

    override fun setIdOnlyAsReferenceAll(asReference: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.IdOnlyAsReferenceCfg(cfg, asReference)
        )

    override fun setIdOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.IdOnlyAsReferenceCfg(cfg, prop, asReference)
        )

    override fun setKeyOnlyAsReferenceAll(): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.KeyOnlyAsReferenceCfg(cfg, true)
        )

    override fun setKeyOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.KeyOnlyAsReferenceCfg(cfg, prop, asReference)
        )

    override fun setDissociateAction(
        prop: ImmutableProp,
        dissociateAction: DissociateAction
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.DissociationActionCfg(cfg, prop, dissociateAction)
        )

    override fun setTargetTransferMode(
        prop: ImmutableProp,
        mode: TargetTransferMode
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.TargetTransferModeCfg(cfg, prop, mode)
        )

    override fun setTargetTransferModeAll(mode: TargetTransferMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.TargetTransferModeCfg(cfg, mode)
        )

    override fun setPessimisticLock(
        entityType: Class<*>,
        lock: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.PessimisticLockCfg(cfg, entityType, lock)
        )

    override fun setPessimisticLockAll(): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.PessimisticLockCfg(cfg, true)
        )

    @Suppress("UNCHECKED_CAST")
    override fun <T : Table<E>> setOptimisticLock(
        tableType: Class<T>,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.OptimisticLockConditionCfg(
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
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.OptimisticLockConditionCfg(
                cfg,
                type,
                behavior,
                condition
            )
        )

    override fun setDeleteMode(mode: DeleteMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractCommandImpl.DeleteModeCfg(cfg, mode))

    override fun setTypeMatchMode(mode: TypeMatchMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(AbstractCommandImpl.TypeMatchModeCfg(cfg, mode))

    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeMatchModeCfg(cfg, mode)
        )

    override fun setAssociatedTypeMatchMode(
        entityType: Class<*>,
        mode: TypeMatchMode
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeMatchModeCfg(cfg, entityType, mode)
        )

    override fun setAssociatedTypeMatchMode(
        prop: ImmutableProp,
        mode: TypeMatchMode
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeMatchModeCfg(cfg, prop, mode)
        )

    override fun setTypeChangeAllowed(allowed: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.TypeChangeAllowedCfg(cfg, allowed)
        )

    override fun setAssociatedTypeChangeAllowedAll(allowed: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeChangeAllowedCfg(cfg, allowed)
        )

    override fun setAssociatedTypeChangeAllowed(
        entityType: Class<*>,
        allowed: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeChangeAllowedCfg(cfg, entityType, allowed)
        )

    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp,
        allowed: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.AssociatedTypeChangeAllowedCfg(cfg, prop, allowed)
        )

    override fun setMaxCommandJoinCount(count: Int): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.MaxCommandJoinCountCfg(cfg, count)
        )

    override fun setDumbBatchAcceptable(acceptable: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.DumbBatchAcceptableCfg(cfg, acceptable)
        )

    override fun setSaveReturningEnabled(enabled: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.SaveReturningEnabledCfg(cfg, enabled)
        )

    override fun setSaveResultReadsAllProperties(
        readsAllProperties: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.SaveResultReadsAllPropertiesCfg(cfg, readsAllProperties)
        )

    override fun setConstraintViolationTranslatable(
        transferable: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.ConstraintViolationTranslatableCfg(cfg, transferable)
        )

    override fun addExceptionTranslator(
        translator: ExceptionTranslator<*>
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractEntitySaveCommandImpl.ExceptionTranslatorCfg(cfg, translator)
        )

    override fun setTransactionRequired(required: Boolean): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.TransactionRequiredCfg(cfg, required)
        )

    override fun setDissociationLogicalDeleteEnabled(
        enabled: Boolean
    ): SimpleEntitySaveCommand<E> =
        SimpleEntitySaveCommandImpl<E>(
            AbstractCommandImpl.DissociationLogicalDeleteEnabledCfg(cfg, enabled)
        )

    override fun execute(con: Connection?, fetcher: Fetcher<E>?): SimpleSaveResult<E> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()
        Saver.validateInstantiableSaveType(
            options.getArument<ImmutableSpi>().__type(),
            options
        )
        return options.sqlClient
            .connectionManager
            .execute(con ?: options.connection) { c ->
                executeImpl(c, fetcher)
            }
    }

    override fun <V : View<E>> execute(
        con: Connection?,
        viewType: Class<V>
    ): SimpleSaveResult.View<E, V> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()
        Saver.validateInstantiableSaveType(
            options.getArument<ImmutableSpi>().__type(),
            options
        )
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        val result = options.sqlClient
            .connectionManager
            .execute(con ?: options.connection) { c ->
                executeImpl(c, metadata.getFetcher())
            }
        return result.toView(metadata.getConverter())
    }

    private fun executeImpl(con: Connection, fetcher: Fetcher<E>?): SimpleSaveResult<E> {
        val options = options<AbstractEntitySaveCommandImpl.OptionsImpl>()

        if (options.isTransactionRequired) {
            Executor.validateMutationConnection(con)
        }

        val entity = options.getArument<ImmutableSpi>()
        val saver = Saver(
            options,
            con,
            entity.__type(),
            fetcher
        )
        return saver.save(entity as E)
    }
}

private fun initialSaveCfg(
    sqlClient: JSqlClientImplementor,
    con: Connection?,
    entity: Any?
): AbstractCommandImpl.Cfg {
    if (entity !is ImmutableSpi) {
        throw IllegalArgumentException("entity must be an immutable object")
    }
    if (!entity.__type().isEntity) {
        throw IllegalArgumentException("the object is not instance of entity class")
    }
    if (entity is DraftSpi) {
        throw IllegalArgumentException("entity cannot be a draft object")
    }
    var cfg: AbstractCommandImpl.Cfg = AbstractCommandImpl.RootCfg(sqlClient, entity)
    if (con != null) {
        cfg = AbstractCommandImpl.ConnectionCfg(cfg, con)
    }
    return cfg
}
