package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.mutation.VersionMode
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.Collections

interface SaveOptions {

    val sqlClient: JSqlClientImplementor

    val connection: Connection?

    val mode: SaveMode

    fun getAssociatedMode(prop: ImmutableProp): AssociatedSaveMode

    val triggers: Triggers?

    fun getKeyMatcher(type: ImmutableType): KeyMatcher

    fun getUpsertMask(type: ImmutableType): UpsertMask<*>?

    fun getAssignment(prop: ImmutableProp): SaveAssignmentLambda? = null

    val assignments: Map<ImmutableProp, SaveAssignmentLambda>
        get() = Collections.emptyMap()

    val columnAssignments: Map<PropertyGetter, SaveAssignmentLambda>
        get() = Collections.emptyMap()

    fun getUpdateWhere(type: ImmutableType): TypedUpdateCondition? = null

    val updateWheres: Map<ImmutableType, TypedUpdateCondition>
        get() = Collections.emptyMap()

    val versionMode: VersionMode
        get() = VersionMode.OPTIMISTIC_LOCK

    val isForceMatchedUpdate: Boolean
        get() = false

    /** Whether matchByKey was requested for the given entity type. */
    fun isKeyMatchingRequired(type: ImmutableType): Boolean = false

    /** Whether an upsert must match the selected target rather than any unique constraint. */
    fun isExactConflictTargetRequired(type: ImmutableType): Boolean = isKeyMatchingRequired(type)

    /** Whether a loaded key group takes precedence over a supplied id for the given type. */
    fun isKeyBasedConflict(type: ImmutableType): Boolean = isKeyMatchingRequired(type)

    fun hasAssignment(type: ImmutableType): Boolean {
        for (assignment in assignments.values) {
            if (assignment.type.isAssignableFrom(type)) {
                return true
            }
        }
        for (assignment in columnAssignments.values) {
            if (assignment.type.isAssignableFrom(type)) {
                return true
            }
        }
        return false
    }

    val deleteMode: DeleteMode

    val maxCommandJoinCount: Int

    fun getDissociateAction(prop: ImmutableProp): DissociateAction

    fun isTargetTransferable(prop: ImmutableProp): Boolean

    val typeMatchMode: TypeMatchMode

    fun getTypeMatchMode(type: ImmutableType): TypeMatchMode = typeMatchMode

    fun getAssociatedTypeMatchMode(prop: ImmutableProp, targetType: ImmutableType): TypeMatchMode

    val isTypeChangeAllowed: Boolean

    fun isTypeChangeAllowed(type: ImmutableType): Boolean = isTypeChangeAllowed

    fun isAssociatedTypeChangeAllowed(prop: ImmutableProp, targetType: ImmutableType): Boolean

    fun isPessimisticLocked(type: ImmutableType): Boolean

    fun getUnloadedVersionBehavior(type: ImmutableType): UnloadedVersionBehavior

    fun getOptimisticLockCondition(type: ImmutableType): UpdateCondition<*, *>?

    fun isAutoCheckingProp(prop: ImmutableProp): Boolean

    fun isIdOnlyAsReference(prop: ImmutableProp?): Boolean

    fun isKeyOnlyAsReference(prop: ImmutableProp?): Boolean

    val isBatchForbidden: Boolean

    val isSaveReturningEnabled: Boolean

    val isSaveResultReadsAllProperties: Boolean

    val isConstraintViolationTranslatable: Boolean

    val exceptionTranslator: ExceptionTranslator<Exception>?

    val isTransactionRequired: Boolean

    val isDissociationLogicalDeleteEnabled: Boolean

    fun withMode(mode: SaveMode): SaveOptions {
        if (this.mode == mode) {
            return this
        }
        return SaveOptionsWithMode(this, mode)
    }

    fun withSqlClient(sqlClient: JSqlClientImplementor): SaveOptions {
        if (this.sqlClient === sqlClient) {
            return this
        }
        return SaveOptionsWithSqlClient(this, sqlClient)
    }

    fun withAssociatedOptions(prop: ImmutableProp): SaveOptions = SaveOptionsForAssociatedProp(this, prop)
}

abstract class AbstractSaveOptionsWrapper(
    private val raw: SaveOptions
) : SaveOptions {

    override val mode: SaveMode get() = raw.mode

    override val sqlClient: JSqlClientImplementor get() = raw.sqlClient

    override val connection: Connection? get() = raw.connection

    override fun getAssociatedMode(prop: ImmutableProp): AssociatedSaveMode =
        raw.getAssociatedMode(prop)

    override val triggers: Triggers? get() = raw.triggers

    override fun getKeyMatcher(type: ImmutableType): KeyMatcher = raw.getKeyMatcher(type)

    override fun getUpsertMask(type: ImmutableType): UpsertMask<*>? = raw.getUpsertMask(type)

    override fun getAssignment(prop: ImmutableProp): SaveAssignmentLambda? =
        raw.getAssignment(prop)

    override val assignments: Map<ImmutableProp, SaveAssignmentLambda>
        get() = raw.assignments

    override val columnAssignments: Map<PropertyGetter, SaveAssignmentLambda>
        get() = raw.columnAssignments

    override fun getUpdateWhere(type: ImmutableType): TypedUpdateCondition? =
        raw.getUpdateWhere(type)

    override val updateWheres: Map<ImmutableType, TypedUpdateCondition>
        get() = raw.updateWheres

    override val versionMode: VersionMode get() = raw.versionMode

    override val isForceMatchedUpdate: Boolean get() = raw.isForceMatchedUpdate

    override fun isKeyMatchingRequired(type: ImmutableType): Boolean =
        raw.isKeyMatchingRequired(type)

    override fun isExactConflictTargetRequired(type: ImmutableType): Boolean =
        raw.isExactConflictTargetRequired(type)

    override fun isKeyBasedConflict(type: ImmutableType): Boolean =
        raw.isKeyBasedConflict(type)

    override fun isTargetTransferable(prop: ImmutableProp): Boolean =
        raw.isTargetTransferable(prop)

    override val typeMatchMode: TypeMatchMode get() = raw.typeMatchMode

    override fun getTypeMatchMode(type: ImmutableType): TypeMatchMode =
        raw.getTypeMatchMode(type)

    override fun getAssociatedTypeMatchMode(
        prop: ImmutableProp,
        targetType: ImmutableType
    ): TypeMatchMode = raw.getAssociatedTypeMatchMode(prop, targetType)

    override val isTypeChangeAllowed: Boolean get() = raw.isTypeChangeAllowed

    override fun isTypeChangeAllowed(type: ImmutableType): Boolean =
        raw.isTypeChangeAllowed(type)

    override fun isAssociatedTypeChangeAllowed(
        prop: ImmutableProp,
        targetType: ImmutableType
    ): Boolean = raw.isAssociatedTypeChangeAllowed(prop, targetType)

    override val deleteMode: DeleteMode get() = raw.deleteMode

    override val maxCommandJoinCount: Int get() = raw.maxCommandJoinCount

    override fun getDissociateAction(prop: ImmutableProp): DissociateAction =
        raw.getDissociateAction(prop)

    override fun isPessimisticLocked(type: ImmutableType): Boolean =
        raw.isPessimisticLocked(type)

    override fun getUnloadedVersionBehavior(type: ImmutableType): UnloadedVersionBehavior =
        raw.getUnloadedVersionBehavior(type)

    override fun getOptimisticLockCondition(type: ImmutableType): UpdateCondition<*, *>? =
        raw.getOptimisticLockCondition(type)

    override fun isAutoCheckingProp(prop: ImmutableProp): Boolean =
        raw.isAutoCheckingProp(prop)

    override fun isIdOnlyAsReference(prop: ImmutableProp?): Boolean =
        raw.isIdOnlyAsReference(prop)

    override fun isKeyOnlyAsReference(prop: ImmutableProp?): Boolean =
        raw.isKeyOnlyAsReference(prop)

    override val isBatchForbidden: Boolean get() = raw.isBatchForbidden

    override val isSaveReturningEnabled: Boolean get() = raw.isSaveReturningEnabled

    override val isSaveResultReadsAllProperties: Boolean
        get() = raw.isSaveResultReadsAllProperties

    override val isConstraintViolationTranslatable: Boolean
        get() = raw.isConstraintViolationTranslatable

    override val exceptionTranslator: ExceptionTranslator<Exception>?
        get() = raw.exceptionTranslator

    override val isTransactionRequired: Boolean get() = raw.isTransactionRequired

    override val isDissociationLogicalDeleteEnabled: Boolean
        get() = raw.isDissociationLogicalDeleteEnabled

    override fun toString(): String = "SaveOptionsProxy"
}

class SaveOptionsWithMode(
    raw: SaveOptions,
    override val mode: SaveMode
) : AbstractSaveOptionsWrapper(raw)

class SaveOptionsWithSqlClient(
    raw: SaveOptions,
    override val sqlClient: JSqlClientImplementor
) : AbstractSaveOptionsWrapper(raw)

class SaveOptionsForAssociatedProp(
    raw: SaveOptions,
    private val prop: ImmutableProp
) : AbstractSaveOptionsWrapper(raw) {

    override val typeMatchMode: TypeMatchMode
        get() = super.getAssociatedTypeMatchMode(prop, prop.targetType)

    override fun getTypeMatchMode(type: ImmutableType): TypeMatchMode =
        super.getAssociatedTypeMatchMode(prop, type)

    override val isTypeChangeAllowed: Boolean
        get() = super.isAssociatedTypeChangeAllowed(prop, prop.targetType)

    override fun isTypeChangeAllowed(type: ImmutableType): Boolean =
        super.isAssociatedTypeChangeAllowed(prop, type)

    override val columnAssignments: Map<PropertyGetter, SaveAssignmentLambda>
        get() = Collections.emptyMap()

    override val versionMode: VersionMode get() = VersionMode.OPTIMISTIC_LOCK

    override val isForceMatchedUpdate: Boolean get() = false

    override fun isExactConflictTargetRequired(type: ImmutableType): Boolean =
        isKeyMatchingRequired(type)

    override fun isKeyBasedConflict(type: ImmutableType): Boolean =
        isKeyMatchingRequired(type)
}
