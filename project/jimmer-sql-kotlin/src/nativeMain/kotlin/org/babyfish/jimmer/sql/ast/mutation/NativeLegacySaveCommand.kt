package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.impl.NativeSaveEngine
import org.babyfish.jimmer.sql.kt.impl.NativeRuntime
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.reflect.KClass

internal abstract class NativeLegacySaveCommandBase<E : Any, S : NativeLegacySaveCommandBase<E, S>> :
    AbstractEntitySaveCommand {

    var mode: SaveMode = SaveMode.UPSERT
    var versionMode: VersionMode = VersionMode.OPTIMISTIC_LOCK
    var associatedMode: AssociatedSaveMode = AssociatedSaveMode.MERGE
    var deleteMode: DeleteMode = DeleteMode.AUTO
    var typeMatchMode: TypeMatchMode? = null

    protected abstract fun self(): S

    override fun setMode(mode: SaveMode): S { this.mode = mode; return self() }
    override fun setVersionMode(mode: VersionMode): S { versionMode = mode; return self() }
    override fun setAssociatedModeAll(mode: AssociatedSaveMode): S { associatedMode = mode; return self() }
    override fun setAssociatedMode(prop: ImmutableProp, mode: AssociatedSaveMode): S = self()
    override fun matchByKey(): S = self()
    override fun setKeyProps(vararg props: ImmutableProp): S = self()
    override fun setKeyProps(group: String, vararg props: ImmutableProp): S = self()
    override fun setKeyProps(vararg props: TypedProp.Single<*, *>): S = self()
    override fun setKeyProps(group: String, vararg props: TypedProp.Single<*, *>): S = self()
    override fun forbidUpdate(): S = self()
    override fun setUpsertMask(mask: UpsertMask<*>): S = self()
    override fun <X, T : Table<X>, V> set(
        tableType: PlatformClass<T>,
        prop: TypedProp.Scalar<X, V>,
        expression: SaveAssignmentExpression<X, T, V>
    ): S = self()
    override fun <X, T : Table<X>> setUpdateWhere(
        tableType: PlatformClass<T>,
        condition: UpdateCondition<X, T>
    ): S = self()
    override fun setAutoIdOnlyTargetCheckingAll(): S = self()
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp): S = self()
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp, checking: Boolean): S = self()
    override fun setIdOnlyAsReferenceAll(asReference: Boolean): S = self()
    override fun setIdOnlyAsReference(prop: ImmutableProp, asReference: Boolean): S = self()
    override fun setKeyOnlyAsReferenceAll(): S = self()
    override fun setKeyOnlyAsReference(prop: ImmutableProp): S = self()
    override fun setKeyOnlyAsReference(prop: ImmutableProp, asReference: Boolean): S = self()
    override fun setDissociateAction(prop: ImmutableProp, dissociateAction: DissociateAction): S = self()
    override fun setTargetTransferMode(prop: ImmutableProp, mode: TargetTransferMode): S = self()
    override fun setTargetTransferModeAll(mode: TargetTransferMode): S = self()
    override fun setDeleteMode(mode: DeleteMode): S { deleteMode = mode; return self() }
    override fun setTypeMatchMode(mode: TypeMatchMode): S { typeMatchMode = mode; return self() }
    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode): S = self()
    override fun setAssociatedTypeMatchMode(entityType: PlatformClass<*>, mode: TypeMatchMode): S = self()
    override fun setAssociatedTypeMatchMode(prop: ImmutableProp, mode: TypeMatchMode): S = self()
    override fun setTypeChangeAllowed(allowed: Boolean): S = self()
    override fun setAssociatedTypeChangeAllowedAll(allowed: Boolean): S = self()
    override fun setAssociatedTypeChangeAllowed(entityType: PlatformClass<*>, allowed: Boolean): S = self()
    override fun setAssociatedTypeChangeAllowed(prop: ImmutableProp, allowed: Boolean): S = self()
    override fun setMaxCommandJoinCount(count: Int): S = self()
    override fun setPessimisticLock(entityType: PlatformClass<*>, lock: Boolean): S = self()
    override fun setPessimisticLock(entityType: PlatformClass<*>): S = self()
    override fun setPessimisticLockAll(): S = self()
    override fun setDumbBatchAcceptable(acceptable: Boolean): S = self()
    override fun setSaveReturningEnabled(enabled: Boolean): S = self()
    override fun setSaveResultReadsAllProperties(readsAllProperties: Boolean): S = self()
    override fun setConstraintViolationTranslatable(transferable: Boolean): S = self()
    override fun addExceptionTranslator(translator: ExceptionTranslator<*>): S = self()
    override fun setTransactionRequired(required: Boolean): S = self()
    override fun setDissociationLogicalDeleteEnabled(enabled: Boolean): S = self()
}

internal class NativeLegacySimpleSaveCommand<E : Any>(
    private val runtime: NativeRuntime,
    private val entity: E
) : NativeLegacySaveCommandBase<E, NativeLegacySimpleSaveCommand<E>>(), SimpleEntitySaveCommand<E> {
    override fun self(): NativeLegacySimpleSaveCommand<E> = this

    override fun setKeyProps(vararg props: ImmutableProp): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyProps(group: String, vararg props: ImmutableProp): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyProps(vararg props: TypedProp.Single<*, *>): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyProps(group: String, vararg props: TypedProp.Single<*, *>): NativeLegacySimpleSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp): NativeLegacySimpleSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp, checking: Boolean): NativeLegacySimpleSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: TypedProp.Association<*, *>): NativeLegacySimpleSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: TypedProp.Association<*, *>, checking: Boolean): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: ImmutableProp): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: ImmutableProp, asReference: Boolean): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: TypedProp.Association<*, *>): NativeLegacySimpleSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: TypedProp.Association<*, *>, asReference: Boolean): NativeLegacySimpleSaveCommand<E> = this
    override fun setPessimisticLock(entityType: PlatformClass<*>, lock: Boolean): NativeLegacySimpleSaveCommand<E> = this
    override fun setPessimisticLock(entityType: PlatformClass<*>): NativeLegacySimpleSaveCommand<E> = this
    override fun setPessimisticLockAll(): NativeLegacySimpleSaveCommand<E> = this

    override fun <T : Table<E>> setOptimisticLock(
        tableType: PlatformClass<T>,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): NativeLegacySimpleSaveCommand<E> = this

    private fun execute0(con: SqlConnection?): SimpleSaveResult<E> {
        val (affected, saved) = NativeSaveEngine(runtime).save(entity, mode, con)
        return SimpleSaveResult(affected, entity, saved)
    }

    override fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): SimpleSaveResult<E> = execute0(con)

    override fun <V : View<E>> execute(
        con: SqlConnection?,
        viewType: PlatformClass<V>
    ): SimpleSaveResult.View<E, V> = execute(con, DtoMetadata.of(viewType))

    override fun <V : View<E>> execute(
        con: SqlConnection?,
        metadata: DtoMetadata<E, V>
    ): SimpleSaveResult.View<E, V> = execute0(con).toView(metadata.converter)
}

internal class NativeLegacyBatchSaveCommand<E : Any>(
    private val runtime: NativeRuntime,
    private val entities: Iterable<E>
) : NativeLegacySaveCommandBase<E, NativeLegacyBatchSaveCommand<E>>(), BatchEntitySaveCommand<E> {
    override fun self(): NativeLegacyBatchSaveCommand<E> = this

    override fun setKeyProps(vararg props: ImmutableProp): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyProps(group: String, vararg props: ImmutableProp): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyProps(vararg props: TypedProp.Single<*, *>): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyProps(group: String, vararg props: TypedProp.Single<*, *>): NativeLegacyBatchSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp): NativeLegacyBatchSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: ImmutableProp, checking: Boolean): NativeLegacyBatchSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: TypedProp.Association<*, *>): NativeLegacyBatchSaveCommand<E> = this
    override fun setAutoIdOnlyTargetChecking(prop: TypedProp.Association<*, *>, checking: Boolean): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: ImmutableProp): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: ImmutableProp, asReference: Boolean): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: TypedProp.Association<*, *>): NativeLegacyBatchSaveCommand<E> = this
    override fun setKeyOnlyAsReference(prop: TypedProp.Association<*, *>, asReference: Boolean): NativeLegacyBatchSaveCommand<E> = this
    override fun setPessimisticLock(entityType: PlatformClass<*>, lock: Boolean): NativeLegacyBatchSaveCommand<E> = this
    override fun setPessimisticLock(entityType: PlatformClass<*>): NativeLegacyBatchSaveCommand<E> = this
    override fun setPessimisticLockAll(): NativeLegacyBatchSaveCommand<E> = this

    override fun <T : Table<E>> setOptimisticLock(
        tableType: PlatformClass<T>,
        unloadedVersionBehavior: UnloadedVersionBehavior,
        condition: UpdateCondition<E, T>
    ): NativeLegacyBatchSaveCommand<E> = this

    private fun execute0(con: SqlConnection?): BatchSaveResult<E> {
        val engine = NativeSaveEngine(runtime)
        val affectedTotal = linkedMapOf<AffectedTable, Int>()
        val items = mutableListOf<BatchSaveResult.Item<E>>()
        for (entity in entities) {
            val (affected, saved) = engine.save(entity, mode, con)
            for ((table, count) in affected) {
                affectedTotal[table] = (affectedTotal[table] ?: 0) + count
            }
            items.add(BatchSaveResult.Item(entity, saved))
        }
        return BatchSaveResult(affectedTotal, items)
    }

    override fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): BatchSaveResult<E> = execute0(con)

    override fun <V : View<E>> execute(
        con: SqlConnection?,
        viewType: PlatformClass<V>
    ): BatchSaveResult.View<E, V> = execute(con, DtoMetadata.of(viewType))

    override fun <V : View<E>> execute(
        con: SqlConnection?,
        metadata: DtoMetadata<E, V>
    ): BatchSaveResult.View<E, V> = execute0(con).toView(metadata.converter)
}
