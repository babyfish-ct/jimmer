package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.meta.immutableTypeKClass
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator

interface AbstractEntitySaveCommand {

    @NewChain
    fun setMode(mode: SaveMode): AbstractEntitySaveCommand

    /**
     * Configure how the `@Version` property of the root entity is saved.
     * This configuration does not propagate to associated entities.
     *
     * The default is [VersionMode.OPTIMISTIC_LOCK]. In
     * [VersionMode.ASSIGNMENT] mode, a loaded version is treated as an
     * ordinary insert/update value and does not enable an implicit optimistic
     * lock or automatic increment.
     *
     * @param mode The version mode, it cannot be `null`
     */
    @NewChain
    fun setVersionMode(mode: VersionMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedModeAll(mode: AssociatedSaveMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedMode(prop: ImmutableProp, mode: AssociatedSaveMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedMode(
        prop: TypedProp.Association<*, *>,
        mode: AssociatedSaveMode
    ): AbstractEntitySaveCommand

    /**
     * Matches root entities by the single key group declared in their model, even when an id is supplied.
     * A supplied id is used only for inserting a new row. Matching an existing row never replaces its id;
     * accepted results contain that existing id.
     *
     * If `setKeyProps` configures the root entity type, that configuration is used instead,
     * regardless of call order. Otherwise, the model must declare exactly one key group, named or unnamed.
     * Missing or ambiguous groups cause an error when the command is executed.
     *
     * The selected key must be loaded; matching never falls back to the supplied id.
     * This configuration applies to the root entity types throughout the saved graph, and does not
     * change other types' matching rules. [SaveMode.INSERT_ONLY] performs no conflict lookup.
     */
    @NewChain
    fun matchByKey(): AbstractEntitySaveCommand

    /**
     * Configures the unnamed key group for the entity type declaring these properties.
     *
     * This defines the key properties without changing the matching priority: a supplied id
     * still takes precedence. Objects without an id can be matched by a loaded key group.
     * It does not enable [matchByKey] automatically.
     * To match root entities by key even when an id is supplied, also call [matchByKey].
     *
     * The configuration applies to this entity type throughout the saved graph.
     * Properties must belong to one type and form a unique key in the database.
     */
    @NewChain
    fun setKeyProps(vararg props: ImmutableProp): AbstractEntitySaveCommand

    /**
     * Configures a named key group without changing id precedence, as in [setKeyProps].
     * Replaces the group of the same name and preserves other key groups.
     */
    @NewChain
    fun setKeyProps(group: String, vararg props: ImmutableProp): AbstractEntitySaveCommand

    /** Typed-property form of [setKeyProps]. */
    @NewChain
    fun setKeyProps(vararg props: TypedProp.Single<*, *>): AbstractEntitySaveCommand

    /** Typed-property form of [setKeyProps]. */
    @NewChain
    fun setKeyProps(group: String, vararg props: TypedProp.Single<*, *>): AbstractEntitySaveCommand

    /**
     * Forbid update assignments derived from entity properties during upsert.
     *
     * This is equivalent to specifying an [UpsertMask] whose updatable
     * property list is empty. A dialect can still render a technical update such as
     * `SET column = column` to resolve a conflict and return the existing row's id
     * or other result fields in one atomic statement. This includes ids needed to save
     * associations, even without an explicit returning request. Such an SQL update can
     * contribute to affected-row counts and invoke database update triggers.
     *
     * This preserves [SaveMode.UPSERT] semantics: an existing row can be accepted
     * and returned even though no property values are assigned from the input.
     * Use [SaveMode.INSERT_IF_ABSENT] to skip conflicting rows instead; those rows
     * are not accepted and must be queried separately if their data is needed.
     */
    @NewChain
    fun forbidUpdate(): AbstractEntitySaveCommand

    /**
     * Set UpsertMask with updatable properties
     *
     * When upsert is executed, existing rows will be updated.
     * By default, the properties is determined by object shape
     *
     * ```
     * updatedProperties = propertiesOf(dynamicEntity) - conflictIdOrKey
     * ```
     *
     * If the UpsertMask is specified,
     *
     * ```
     * updatedProperties = (
     *      propertiesOf(dynamicEntity) - conflictIdOrKey
     * ) & upsertMask.updatableProps
     * ```
     *
     * @param props Properties that can be updated
     *              - An empty array selects no entity properties for update
     *              - all properties must belong to one entity type
     */
    @NewChain
    fun setUpsertMask(vararg props: ImmutableProp): AbstractEntitySaveCommand

    /**
     * Set UpsertMask with updatable properties
     *
     * When upsert is executed, existing rows will be updated.
     * By default, the properties is determined by object shape
     *
     * ```
     * updatedProperties = propertiesOf(dynamicEntity) - conflictIdOrKey
     * ```
     *
     * If the UpsertMask is specified,
     *
     * ```
     * updatedProperties = (
     *      propertiesOf(dynamicEntity) - conflictIdOrKey
     * ) & upsertMask.updatableProps
     * ```
     *
     * @param props Properties that can be updated
     *              - An empty array selects no entity properties for update
     *              - all properties must belong to one entity type
     */
    @NewChain
    fun setUpsertMask(vararg props: TypedProp.Single<*, *>): AbstractEntitySaveCommand

    /**
     * Set UpsertMask object
     *
     * When upsert is executed, existing rows will be updated
     * and non-existing rows will be inserted.
     * By default, the properties is determined by object shape
     *
     * ```
     * insertedProperties = propertiesOf(dynamicEntity)
     * updatedProperties = propertiesOf(dynamicEntity) - conflictIdOrKey
     * ```
     *
     * If the UpsertMask is specified,
     *
     * ```
     * insertedProperties = (
     *      propertiesOf(dynamicEntity) & upsertMask.insertableProps
     * ) + conflictIdOrKey
     * updatedProperties = (
     *      propertiesOf(dynamicEntity) - conflictIdOrKey
     * ) & upsertMask.updatableProps
     * ```
     *
     * @param mask The upsert mask object, it cannot be null
     */
    @NewChain
    fun setUpsertMask(mask: UpsertMask<*>): AbstractEntitySaveCommand

    /**
     * Replaces the value expression of an update assignment already selected
     * by the loaded save shape. It does not add an unloaded update target.
     */
    @NewChain
    fun <E, T : Table<E>, V> set(
        tableType: PlatformClass<T>,
        prop: TypedProp.Scalar<E, V>,
        expression: SaveAssignmentExpression<E, T, V>
    ): AbstractEntitySaveCommand

    @NewChain
    fun <E, T : Table<E>> setUpdateWhere(
        tableType: PlatformClass<T>,
        condition: UpdateCondition<E, T>
    ): AbstractEntitySaveCommand

    @NewChain
    fun setAutoIdOnlyTargetCheckingAll(): AbstractEntitySaveCommand

    @NewChain
    fun setAutoIdOnlyTargetChecking(prop: TypedProp.Association<*, *>): AbstractEntitySaveCommand

    @NewChain
    fun setAutoIdOnlyTargetChecking(
        prop: TypedProp.Association<*, *>,
        checking: Boolean
    ): AbstractEntitySaveCommand

    @NewChain
    fun setAutoIdOnlyTargetChecking(prop: ImmutableProp): AbstractEntitySaveCommand

    @NewChain
    fun setAutoIdOnlyTargetChecking(prop: ImmutableProp, checking: Boolean): AbstractEntitySaveCommand

    /**
     * Sets the default interpretation of id-only objects, including the root object.
     * Association-specific settings override this default.
     *
     * @see setIdOnlyAsReference
     */
    @NewChain
    fun setIdOnlyAsReferenceAll(asReference: Boolean): AbstractEntitySaveCommand

    /**
     * Specifies whether id-only targets of the association represent existing objects.
     * For an inverse association backed by a foreign key, references only update that foreign key;
     * they are not inserted, even when the associated save mode permits insertion.
     * The reference is identified before the framework adds the back-reference.
     * An explicitly supplied back-reference or any other loaded non-id property makes the target an entity.
     *
     * When `asReference` is `false`, id-only targets follow the associated save mode as entities.
     * Explicit assignments, forced matched updates and non-IGNORE unloaded-version behavior retain their
     * entity mutation semantics. Target checking and transfer restrictions still apply.
     *
     * @param prop The association property
     * @param asReference Whether id-only targets represent references
     * @return The configured command
     */
    @NewChain
    fun setIdOnlyAsReference(prop: ImmutableProp, asReference: Boolean): AbstractEntitySaveCommand

    /**
     * @see setIdOnlyAsReference
     */
    @NewChain
    fun setIdOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): AbstractEntitySaveCommand

    @NewChain
    fun setKeyOnlyAsReferenceAll(): AbstractEntitySaveCommand

    @NewChain
    fun setKeyOnlyAsReference(prop: ImmutableProp): AbstractEntitySaveCommand

    @NewChain
    fun setKeyOnlyAsReference(prop: ImmutableProp, asReference: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setKeyOnlyAsReference(prop: TypedProp.Association<*, *>): AbstractEntitySaveCommand

    @NewChain
    fun setKeyOnlyAsReference(
        prop: TypedProp.Association<*, *>,
        asReference: Boolean
    ): AbstractEntitySaveCommand

    @NewChain
    fun setDissociateAction(
        prop: TypedProp.Reference<*, *>,
        dissociateAction: DissociateAction
    ): AbstractEntitySaveCommand = setDissociateAction(prop.unwrap(), dissociateAction)

    @NewChain
    fun setDissociateAction(
        prop: ImmutableProp,
        dissociateAction: DissociateAction
    ): AbstractEntitySaveCommand

    @NewChain
    fun setTargetTransferMode(
        prop: TypedProp.ReferenceList<*, *>,
        mode: TargetTransferMode
    ): AbstractEntitySaveCommand = setTargetTransferMode(prop.unwrap(), mode)

    @NewChain
    fun setTargetTransferMode(
        prop: ImmutableProp,
        mode: TargetTransferMode
    ): AbstractEntitySaveCommand

    @NewChain
    fun setTargetTransferModeAll(mode: TargetTransferMode): AbstractEntitySaveCommand

    @NewChain
    fun setDeleteMode(mode: DeleteMode): AbstractEntitySaveCommand

    @NewChain
    fun setTypeMatchMode(mode: TypeMatchMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeMatchMode(entityType: PlatformClass<*>, mode: TypeMatchMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeMatchMode(prop: ImmutableProp, mode: TypeMatchMode): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeMatchMode(
        prop: TypedProp.Association<*, *>,
        mode: TypeMatchMode
    ): AbstractEntitySaveCommand = setAssociatedTypeMatchMode(prop.unwrap(), mode)

    @NewChain
    fun setTypeChangeAllowed(): AbstractEntitySaveCommand = setTypeChangeAllowed(true)

    @NewChain
    fun setTypeChangeAllowed(allowed: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeChangeAllowedAll(): AbstractEntitySaveCommand =
        setAssociatedTypeChangeAllowedAll(true)

    @NewChain
    fun setAssociatedTypeChangeAllowedAll(allowed: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeChangeAllowed(entityType: PlatformClass<*>): AbstractEntitySaveCommand =
        setAssociatedTypeChangeAllowed(entityType, true)

    @NewChain
    fun setAssociatedTypeChangeAllowed(entityType: PlatformClass<*>, allowed: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeChangeAllowed(prop: ImmutableProp): AbstractEntitySaveCommand =
        setAssociatedTypeChangeAllowed(prop, true)

    @NewChain
    fun setAssociatedTypeChangeAllowed(prop: ImmutableProp, allowed: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setAssociatedTypeChangeAllowed(prop: TypedProp.Association<*, *>): AbstractEntitySaveCommand =
        setAssociatedTypeChangeAllowed(prop, true)

    @NewChain
    fun setAssociatedTypeChangeAllowed(
        prop: TypedProp.Association<*, *>,
        allowed: Boolean
    ): AbstractEntitySaveCommand = setAssociatedTypeChangeAllowed(prop.unwrap(), allowed)

    @NewChain
    fun setMaxCommandJoinCount(count: Int): AbstractEntitySaveCommand

    @NewChain
    fun setPessimisticLock(entityType: PlatformClass<*>, lock: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setPessimisticLock(entityType: PlatformClass<*>): AbstractEntitySaveCommand

    @NewChain
    fun setPessimisticLockAll(): AbstractEntitySaveCommand

    @NewChain
    fun setDumbBatchAcceptable(): AbstractEntitySaveCommand

    @NewChain
    fun setDumbBatchAcceptable(acceptable: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setSaveReturningEnabled(): AbstractEntitySaveCommand = setSaveReturningEnabled(true)

    @NewChain
    fun setSaveReturningEnabled(enabled: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setSaveResultReadsAllProperties(): AbstractEntitySaveCommand =
        setSaveResultReadsAllProperties(true)

    @NewChain
    fun setSaveResultReadsAllProperties(readsAllProperties: Boolean): AbstractEntitySaveCommand

    /**
     * Override whether this save command should let Jimmer investigate SQL
     * constraint violations and translate them into higher-level save
     * exceptions, such as [org.babyfish.jimmer.sql.exception.SaveException.NotUnique].
     *
     * When disabled, no constraint-investigation queries or savepoints are
     * used for this mechanism. The original database exception still goes
     * through the ordinary [ExceptionTranslator] pipeline.
     */
    @NewChain
    fun setConstraintViolationTranslatable(transferable: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun addExceptionTranslator(translator: ExceptionTranslator<*>): AbstractEntitySaveCommand

    @NewChain
    fun setTransactionRequired(required: Boolean): AbstractEntitySaveCommand

    @NewChain
    fun setDissociationLogicalDeleteEnabled(enabled: Boolean): AbstractEntitySaveCommand
}
