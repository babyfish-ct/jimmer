package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.View
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import java.sql.Connection

interface BatchEntitySaveCommand<E : Any> :
    Executable<BatchSaveResult<E>>,
    AbstractEntitySaveCommand {

    @NewChain
    override fun setMode(mode: SaveMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setVersionMode(mode: VersionMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedModeAll(mode: AssociatedSaveMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedMode(
        prop: ImmutableProp,
        mode: AssociatedSaveMode
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedMode(
        prop: TypedProp.Association<*, *>,
        mode: AssociatedSaveMode
    ): BatchEntitySaveCommand<E> = setAssociatedMode(prop.unwrap(), mode)

    @NewChain
    override fun matchByKey(): BatchEntitySaveCommand<E>

    @NewChain
    override fun setKeyProps(vararg props: ImmutableProp): BatchEntitySaveCommand<E> =
        setKeyProps("", *props)

    @NewChain
    override fun setKeyProps(
        group: String,
        vararg props: ImmutableProp
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setKeyProps(vararg props: TypedProp.Single<*, *>): BatchEntitySaveCommand<E> =
        setKeyProps("", *props)

    @NewChain
    override fun setKeyProps(
        group: String,
        vararg props: TypedProp.Single<*, *>
    ): BatchEntitySaveCommand<E> {
        val unwrappedProps = Array<ImmutableProp>(props.size) { props[it].unwrap() }
        return setKeyProps(group, *unwrappedProps)
    }

    @NewChain
    override fun forbidUpdate(): BatchEntitySaveCommand<E>

    @NewChain
    override fun setUpsertMask(vararg props: ImmutableProp): BatchEntitySaveCommand<E> {
        if (props.isEmpty()) {
            return forbidUpdate()
        }
        var mask: UpsertMask<*> = UpsertMask.of(props[0].declaringType.javaClass)
        for (prop in props) {
            mask = mask.addUpdatableProp(prop)
        }
        return setUpsertMask(mask)
    }

    @NewChain
    override fun setUpsertMask(vararg props: TypedProp.Single<*, *>): BatchEntitySaveCommand<E> {
        if (props.isEmpty()) {
            return forbidUpdate()
        }
        var mask: UpsertMask<*> = UpsertMask.of(props[0].unwrap().declaringType.javaClass)
        for (prop in props) {
            mask = mask.addUpdatableProp(prop.unwrap())
        }
        return setUpsertMask(mask)
    }

    @NewChain
    override fun setUpsertMask(mask: UpsertMask<*>): BatchEntitySaveCommand<E>

    @NewChain
    override fun <X, T : Table<X>, V> set(
        tableType: Class<T>,
        prop: TypedProp.Scalar<X, V>,
        expression: SaveAssignmentExpression<X, T, V>
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun <X, T : Table<X>> setUpdateWhere(
        tableType: Class<T>,
        condition: UpdateCondition<X, T>
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAutoIdOnlyTargetCheckingAll(): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: TypedProp.Association<*, *>
    ): BatchEntitySaveCommand<E> = setAutoIdOnlyTargetChecking(prop.unwrap())

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: TypedProp.Association<*, *>,
        checking: Boolean
    ): BatchEntitySaveCommand<E> = setAutoIdOnlyTargetChecking(prop.unwrap(), checking)

    @NewChain
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp): BatchEntitySaveCommand<E> =
        setAutoIdOnlyTargetChecking(prop, true)

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: ImmutableProp,
        checking: Boolean
    ): BatchEntitySaveCommand<E>

    override fun setIdOnlyAsReferenceAll(asReference: Boolean): BatchEntitySaveCommand<E>

    override fun setIdOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): BatchEntitySaveCommand<E> = setIdOnlyAsReference(prop.unwrap(), asReference)

    override fun setIdOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setKeyOnlyAsReferenceAll(): BatchEntitySaveCommand<E>

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: TypedProp.Association<*, *>
    ): BatchEntitySaveCommand<E> = setKeyOnlyAsReference(prop.unwrap(), true)

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): BatchEntitySaveCommand<E> = setKeyOnlyAsReference(prop.unwrap(), asReference)

    @NewChain
    override fun setKeyOnlyAsReference(prop: ImmutableProp): BatchEntitySaveCommand<E> =
        setKeyOnlyAsReference(prop, true)

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setDissociateAction(
        prop: TypedProp.Reference<*, *>,
        dissociateAction: DissociateAction
    ): BatchEntitySaveCommand<E> = setDissociateAction(prop.unwrap(), dissociateAction)

    @NewChain
    override fun setDissociateAction(
        prop: ImmutableProp,
        dissociateAction: DissociateAction
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setTargetTransferMode(
        prop: TypedProp.ReferenceList<*, *>,
        mode: TargetTransferMode
    ): BatchEntitySaveCommand<E> = setTargetTransferMode(prop.unwrap(), mode)

    @NewChain
    override fun setTargetTransferMode(
        prop: ImmutableProp,
        mode: TargetTransferMode
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setTargetTransferModeAll(mode: TargetTransferMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setTypeMatchMode(mode: TypeMatchMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        entityType: Class<*>,
        mode: TypeMatchMode
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        prop: ImmutableProp,
        mode: TypeMatchMode
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        prop: TypedProp.Association<*, *>,
        mode: TypeMatchMode
    ): BatchEntitySaveCommand<E> = setAssociatedTypeMatchMode(prop.unwrap(), mode)

    @NewChain
    override fun setTypeChangeAllowed(): BatchEntitySaveCommand<E> =
        setTypeChangeAllowed(true)

    @NewChain
    override fun setTypeChangeAllowed(allowed: Boolean): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowedAll(): BatchEntitySaveCommand<E> =
        setAssociatedTypeChangeAllowedAll(true)

    @NewChain
    override fun setAssociatedTypeChangeAllowedAll(
        allowed: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        entityType: Class<*>
    ): BatchEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(entityType, true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        entityType: Class<*>,
        allowed: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp
    ): BatchEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop, true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp,
        allowed: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: TypedProp.Association<*, *>
    ): BatchEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop.unwrap(), true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: TypedProp.Association<*, *>,
        allowed: Boolean
    ): BatchEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop.unwrap(), allowed)

    @NewChain
    override fun setPessimisticLock(
        entityType: Class<*>,
        lock: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setPessimisticLock(entityType: Class<*>): BatchEntitySaveCommand<E> =
        setPessimisticLock(entityType, true)

    @NewChain
    override fun setPessimisticLockAll(): BatchEntitySaveCommand<E>

    /**
     * Example:
     * ```
     * sqlClient
     *     .getEntities()
     *     .saveEntitiesCommand(
     *         Arrays.asList(process1, process2, process3)
     *     )
     *     .setOptimisticLock(ProcessTable.class, (table, vf) -> {
     *         return Predicate.and(
     *             table.version().eq(vf.newNumber(ProcessProps.VERSION)),
     *             table.status().eq(States.PENDING)
     *         );
     *     })
     *     .execute()
     * ```
     */
    @NewChain
    fun <T : Table<E>> setOptimisticLock(
        tableType: Class<T>,
        condition: UpdateCondition<E, T>
    ): BatchEntitySaveCommand<E> =
        setOptimisticLock(tableType, UnloadedVersionBehavior.IGNORE, condition)

    /**
     * Example:
     * ```
     * sqlClient
     *     .getEntities()
     *     .saveEntitiesCommand(
     *         Arrays.asList(process1, process2, process3)
     *     )
     *     .setOptimisticLock(ProcessTable.class, UnloadedVersionBehavior.INCREASE, (table, vf) -> {
     *         return Predicate.and(
     *             table.version().eq(vf.newNumber(ProcessProps.VERSION)),
     *             table.status().eq(States.PENDING)
     *         );
     *     })
     *     .execute()
     * ```
     */
    @NewChain
    fun <T : Table<E>> setOptimisticLock(
        tableType: Class<T>,
        unloadedVersionBehavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun setDeleteMode(mode: DeleteMode): BatchEntitySaveCommand<E>

    @NewChain
    override fun setMaxCommandJoinCount(count: Int): BatchEntitySaveCommand<E>

    override fun setDumbBatchAcceptable(): BatchEntitySaveCommand<E> =
        setDumbBatchAcceptable(true)

    override fun setDumbBatchAcceptable(acceptable: Boolean): BatchEntitySaveCommand<E>

    override fun setSaveReturningEnabled(): BatchEntitySaveCommand<E> =
        setSaveReturningEnabled(true)

    override fun setSaveReturningEnabled(enabled: Boolean): BatchEntitySaveCommand<E>

    override fun setSaveResultReadsAllProperties(): BatchEntitySaveCommand<E> =
        setSaveResultReadsAllProperties(true)

    override fun setSaveResultReadsAllProperties(
        readsAllProperties: Boolean
    ): BatchEntitySaveCommand<E>

    override fun setConstraintViolationTranslatable(
        transferable: Boolean
    ): BatchEntitySaveCommand<E>

    @NewChain
    override fun addExceptionTranslator(
        translator: ExceptionTranslator<*>
    ): BatchEntitySaveCommand<E>

    override fun setTransactionRequired(required: Boolean): BatchEntitySaveCommand<E>

    override fun setDissociationLogicalDeleteEnabled(
        enabled: Boolean
    ): BatchEntitySaveCommand<E>

    override fun execute(): BatchSaveResult<E> = execute(null, null as Fetcher<E>?)

    override fun execute(con: Connection?): BatchSaveResult<E> =
        execute(con, null as Fetcher<E>?)

    fun execute(fetcher: Fetcher<E>?): BatchSaveResult<E> =
        execute(null, fetcher)

    fun <V : View<E>> execute(viewType: Class<V>): BatchSaveResult.View<E, V> =
        execute(null, viewType)

    fun execute(con: Connection?, fetcher: Fetcher<E>?): BatchSaveResult<E>

    fun <V : View<E>> execute(
        con: Connection?,
        viewType: Class<V>
    ): BatchSaveResult.View<E, V>
}
