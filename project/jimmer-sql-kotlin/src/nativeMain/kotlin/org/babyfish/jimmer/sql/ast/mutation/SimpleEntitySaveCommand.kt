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
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.meta.immutableTypeKClass
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import kotlin.reflect.KClass
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface SimpleEntitySaveCommand<E : Any> :
    Executable<SimpleSaveResult<E>>,
    AbstractEntitySaveCommand {

    @NewChain
    override fun setMode(mode: SaveMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setVersionMode(mode: VersionMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedModeAll(mode: AssociatedSaveMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedMode(
        prop: ImmutableProp,
        mode: AssociatedSaveMode
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedMode(
        prop: TypedProp.Association<*, *>,
        mode: AssociatedSaveMode
    ): SimpleEntitySaveCommand<E> = setAssociatedMode(prop.unwrap(), mode)

    @NewChain
    override fun matchByKey(): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setKeyProps(vararg props: ImmutableProp): SimpleEntitySaveCommand<E> =
        setKeyProps("", *props)

    @NewChain
    override fun setKeyProps(
        group: String,
        vararg props: ImmutableProp
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setKeyProps(
        vararg props: TypedProp.Single<*, *>
    ): SimpleEntitySaveCommand<E> = setKeyProps("", *props)

    @NewChain
    override fun setKeyProps(
        group: String,
        vararg props: TypedProp.Single<*, *>
    ): SimpleEntitySaveCommand<E> {
        val unwrappedProps = Array<ImmutableProp>(props.size) { props[it].unwrap() }
        return setKeyProps(group, *unwrappedProps)
    }

    @NewChain
    override fun forbidUpdate(): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setUpsertMask(vararg props: ImmutableProp): SimpleEntitySaveCommand<E> {
        if (props.isEmpty()) {
            return forbidUpdate()
        }
        var mask: UpsertMask<*> = UpsertMask.of(platformClassOf(immutableTypeKClass(props[0].declaringType)))
        for (prop in props) {
            mask = mask.addUpdatableProp(prop)
        }
        return setUpsertMask(mask)
    }

    @NewChain
    override fun setUpsertMask(vararg props: TypedProp.Single<*, *>): SimpleEntitySaveCommand<E> {
        if (props.isEmpty()) {
            return forbidUpdate()
        }
        var mask: UpsertMask<*> = UpsertMask.of(platformClassOf(immutableTypeKClass(props[0].unwrap().declaringType)))
        for (prop in props) {
            mask = mask.addUpdatableProp(prop.unwrap())
        }
        return setUpsertMask(mask)
    }

    @NewChain
    override fun setUpsertMask(mask: UpsertMask<*>): SimpleEntitySaveCommand<E>

    @NewChain
    override fun <X, T : Table<X>, V> set(
        tableType: PlatformClass<T>,
        prop: TypedProp.Scalar<X, V>,
        expression: SaveAssignmentExpression<X, T, V>
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun <X, T : Table<X>> setUpdateWhere(
        tableType: PlatformClass<T>,
        condition: UpdateCondition<X, T>
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAutoIdOnlyTargetCheckingAll(): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: TypedProp.Association<*, *>
    ): SimpleEntitySaveCommand<E> = setAutoIdOnlyTargetChecking(prop.unwrap())

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: TypedProp.Association<*, *>,
        checking: Boolean
    ): SimpleEntitySaveCommand<E> = setAutoIdOnlyTargetChecking(prop.unwrap(), checking)

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: ImmutableProp
    ): SimpleEntitySaveCommand<E> = setAutoIdOnlyTargetChecking(prop, true)

    @NewChain
    override fun setAutoIdOnlyTargetChecking(
        prop: ImmutableProp,
        checking: Boolean
    ): SimpleEntitySaveCommand<E>

    override fun setIdOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E> = setIdOnlyAsReference(prop.unwrap(), asReference)

    @NewChain
    override fun setIdOnlyAsReferenceAll(asReference: Boolean): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setIdOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setKeyOnlyAsReferenceAll(): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: TypedProp.Association<*, *>
    ): SimpleEntitySaveCommand<E> = setKeyOnlyAsReference(prop.unwrap(), true)

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E> = setKeyOnlyAsReference(prop.unwrap(), asReference)

    @NewChain
    override fun setKeyOnlyAsReference(prop: ImmutableProp): SimpleEntitySaveCommand<E> =
        setKeyOnlyAsReference(prop, true)

    @NewChain
    override fun setKeyOnlyAsReference(
        prop: ImmutableProp,
        asReference: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setDissociateAction(
        prop: TypedProp.Reference<*, *>,
        dissociateAction: DissociateAction
    ): SimpleEntitySaveCommand<E> = setDissociateAction(prop.unwrap(), dissociateAction)

    @NewChain
    override fun setDissociateAction(
        prop: ImmutableProp,
        dissociateAction: DissociateAction
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setTargetTransferMode(
        prop: TypedProp.ReferenceList<*, *>,
        mode: TargetTransferMode
    ): SimpleEntitySaveCommand<E> = setTargetTransferMode(prop.unwrap(), mode)

    @NewChain
    override fun setTargetTransferMode(
        prop: ImmutableProp,
        mode: TargetTransferMode
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setTargetTransferModeAll(mode: TargetTransferMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setTypeMatchMode(mode: TypeMatchMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        entityType: PlatformClass<*>,
        mode: TypeMatchMode
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        prop: ImmutableProp,
        mode: TypeMatchMode
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeMatchMode(
        prop: TypedProp.Association<*, *>,
        mode: TypeMatchMode
    ): SimpleEntitySaveCommand<E> = setAssociatedTypeMatchMode(prop.unwrap(), mode)

    @NewChain
    override fun setTypeChangeAllowed(): SimpleEntitySaveCommand<E> =
        setTypeChangeAllowed(true)

    @NewChain
    override fun setTypeChangeAllowed(allowed: Boolean): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowedAll(): SimpleEntitySaveCommand<E> =
        setAssociatedTypeChangeAllowedAll(true)

    @NewChain
    override fun setAssociatedTypeChangeAllowedAll(
        allowed: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        entityType: PlatformClass<*>
    ): SimpleEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(entityType, true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        entityType: PlatformClass<*>,
        allowed: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp
    ): SimpleEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop, true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: ImmutableProp,
        allowed: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: TypedProp.Association<*, *>
    ): SimpleEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop.unwrap(), true)

    @NewChain
    override fun setAssociatedTypeChangeAllowed(
        prop: TypedProp.Association<*, *>,
        allowed: Boolean
    ): SimpleEntitySaveCommand<E> = setAssociatedTypeChangeAllowed(prop.unwrap(), allowed)

    @NewChain
    override fun setPessimisticLock(
        entityType: PlatformClass<*>,
        lock: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setPessimisticLock(entityType: PlatformClass<*>): SimpleEntitySaveCommand<E> =
        setPessimisticLock(entityType, true)

    @NewChain
    override fun setPessimisticLockAll(): SimpleEntitySaveCommand<E>

    /**
     * Example:
     * ```
     * sqlClient
     *     .getEntities()
     *     .saveCommand(process)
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
        tableType: PlatformClass<T>,
        condition: UpdateCondition<E, T>
    ): SimpleEntitySaveCommand<E> =
        setOptimisticLock(tableType, UnloadedVersionBehavior.IGNORE, condition)

    /**
     * Example:
     * ```
     * sqlClient
     *     .getEntities()
     *     .saveCommand(process)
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
        tableType: PlatformClass<T>,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setDeleteMode(mode: DeleteMode): SimpleEntitySaveCommand<E>

    @NewChain
    override fun setMaxCommandJoinCount(count: Int): SimpleEntitySaveCommand<E>

    override fun setDumbBatchAcceptable(): SimpleEntitySaveCommand<E> =
        setDumbBatchAcceptable(true)

    override fun setDumbBatchAcceptable(acceptable: Boolean): SimpleEntitySaveCommand<E>

    override fun setSaveReturningEnabled(): SimpleEntitySaveCommand<E> =
        setSaveReturningEnabled(true)

    override fun setSaveReturningEnabled(enabled: Boolean): SimpleEntitySaveCommand<E>

    override fun setSaveResultReadsAllProperties(): SimpleEntitySaveCommand<E> =
        setSaveResultReadsAllProperties(true)

    override fun setSaveResultReadsAllProperties(
        readsAllProperties: Boolean
    ): SimpleEntitySaveCommand<E>

    override fun setConstraintViolationTranslatable(
        transferable: Boolean
    ): SimpleEntitySaveCommand<E>

    @NewChain
    override fun addExceptionTranslator(
        translator: ExceptionTranslator<*>
    ): SimpleEntitySaveCommand<E>

    override fun setTransactionRequired(required: Boolean): SimpleEntitySaveCommand<E>

    override fun setDissociationLogicalDeleteEnabled(
        enabled: Boolean
    ): SimpleEntitySaveCommand<E>

    override fun execute(): SimpleSaveResult<E> = execute(null, null as Fetcher<E>?)

    override fun execute(con: SqlConnection?): SimpleSaveResult<E> =
        execute(con, null as Fetcher<E>?)

    fun execute(fetcher: Fetcher<E>?): SimpleSaveResult<E> =
        execute(null, fetcher)

    fun <V : View<E>> execute(viewType: PlatformClass<V>): SimpleSaveResult.View<E, V> =
        execute(null, viewType)

    fun <V : View<E>> execute(viewType: KClass<V>): SimpleSaveResult.View<E, V> {
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        return execute(metadata)
    }

    fun <V : View<E>> execute(metadata: DtoMetadata<E, V>): SimpleSaveResult.View<E, V> =
        execute(null, null as Fetcher<E>?).toView(metadata.converter)

    fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): SimpleSaveResult<E>

    fun <V : View<E>> execute(
        con: SqlConnection?,
        viewType: PlatformClass<V>
    ): SimpleSaveResult.View<E, V>

    fun <V : View<E>> execute(
        con: SqlConnection?,
        viewType: KClass<V>
    ): SimpleSaveResult.View<E, V> {
        val metadata: DtoMetadata<E, V> = DtoMetadata.of(viewType)
        return execute(con, metadata)
    }

    fun <V : View<E>> execute(
        con: SqlConnection?,
        metadata: DtoMetadata<E, V>
    ): SimpleSaveResult.View<E, V> =
        execute(con, null as Fetcher<E>?).toView(metadata.converter)
}
