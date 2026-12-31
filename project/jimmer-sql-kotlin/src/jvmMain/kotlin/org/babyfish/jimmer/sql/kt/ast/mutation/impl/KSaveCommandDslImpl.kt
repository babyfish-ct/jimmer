package org.babyfish.jimmer.sql.kt.ast.mutation.impl

import org.babyfish.jimmer.kt.toImmutableProp
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.mutation.SaveCommandImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.mutation.*
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.impl.JavaToKotlinNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.impl.JavaToKotlinNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.impl.toJavaPredicate
import org.babyfish.jimmer.sql.kt.ast.expression.toAst
import org.babyfish.jimmer.sql.kt.ast.mutation.KSaveCommandDsl
import org.babyfish.jimmer.sql.kt.ast.mutation.KSaveCommandPartialDsl
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable
import org.babyfish.jimmer.sql.kt.ast.table.impl.KNonNullTableExImpl
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

internal class KSaveCommandDslImpl(
    internal var javaCommand: AbstractEntitySaveCommand
) : KSaveCommandDsl {

    override fun setMode(mode: SaveMode) {
        javaCommand = javaCommand.setMode(mode)
    }

    override fun setVersionMode(mode: VersionMode) {
        javaCommand = javaCommand.setVersionMode(mode)
    }

    override fun setAssociatedModeAll(mode: AssociatedSaveMode) {
        javaCommand = javaCommand.setAssociatedModeAll(mode)
    }

    override fun setAssociatedMode(prop: KProperty1<*, *>, mode: AssociatedSaveMode) {
        javaCommand = javaCommand.setAssociatedMode(prop.toImmutableProp(), mode)
    }

    override fun setAssociatedMode(prop: ImmutableProp, mode: AssociatedSaveMode) {
        javaCommand = javaCommand.setAssociatedMode(prop, mode)
    }

    override fun setAssociatedMode(prop: TypedProp.Association<*, *>, mode: AssociatedSaveMode) {
        javaCommand = javaCommand.setAssociatedMode(prop, mode)
    }

    override fun matchByKey() {
        javaCommand = javaCommand.matchByKey()
    }

    override fun <E : Any> setKeyProps(vararg keyProps: KProperty1<E, *>) {
        javaCommand = javaCommand.setKeyProps(
            *keyProps.map { it.toImmutableProp() }.toTypedArray()
        )
    }

    override fun <E : Any> setKeyProps(vararg keyProps: TypedProp.Single<E, *>) {
        javaCommand = javaCommand.setKeyProps(*keyProps)
    }

    override fun <E : Any> setKeyProps(group: String, vararg keyProps: KProperty1<E, *>) {
        javaCommand = javaCommand.setKeyProps(
            group,
            *keyProps.map { it.toImmutableProp() }.toTypedArray()
        )
    }

    override fun <E : Any> setKeyProps(group: String, vararg keyProps: TypedProp.Single<E, *>) {
        javaCommand = javaCommand.setKeyProps(group, *keyProps)
    }

    override fun forbidUpdate() {
        javaCommand = javaCommand.forbidUpdate()
    }

    override fun <E : Any> setUpsertMask(vararg props: ImmutableProp) {
        javaCommand = javaCommand.setUpsertMask(*props)
    }

    override fun <E : Any> setUpsertMask(vararg props: KProperty1<E, *>) {
        javaCommand = javaCommand.setUpsertMask(*props.map { it.toImmutableProp() }.toTypedArray())
    }

    override fun <E : Any> setUpsertMask(vararg props: TypedProp.Single<E, *>) {
        javaCommand = javaCommand.setUpsertMask(*props.map { it.unwrap() }.toTypedArray())
    }

    override fun setUpsertMask(mask: UpsertMask<*>) {
        javaCommand = javaCommand.setUpsertMask(mask)
    }

    override fun <E : Any, V : Any> set(
        prop: KProperty1<E, V>,
        block: KSaveCommandPartialDsl.AssignmentContext<E>.() -> KNonNullExpression<V>
    ) {
        setImpl(prop, block)
    }

    override fun <E : Any, V : Any> setNullable(
        prop: KProperty1<E, V?>,
        block: KSaveCommandPartialDsl.AssignmentContext<E>.() -> KExpression<V>
    ) {
        setImpl(prop, block)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E : Any> setImpl(
        prop: KProperty1<E, *>,
        block: KSaveCommandPartialDsl.AssignmentContext<E>.() -> KExpression<*>
    ) {
        val immutableProp = prop.toImmutableProp()
        javaCommand = (javaCommand as SaveCommandImplementor).setEntityAssignment(
            immutableProp,
            SaveAssignmentExpression<Any, Table<Any>, Any> { table, factory ->
                block(
                    object : KSaveCommandPartialDsl.AssignmentContext<E> {
                        override val target: KNonNullTable<E> =
                            KNonNullTableExImpl(
                                if (table is TableProxy<*>) {
                                    (table as TableProxy<E>).__unwrap()!!
                                } else {
                                    table as TableImplementor<E>
                                },
                                "The target table provided by save assignment does not support join"
                            )

                        override fun <X : Any> newNonNull(
                            prop: KProperty1<E, X>
                        ): KNonNullExpression<X> =
                            JavaToKotlinNonNullExpression(
                                factory.newValue<X>(prop.toImmutableProp()) as ExpressionImplementor<X>
                            )

                        override fun <X : Any> newNullable(
                            prop: KProperty1<E, X?>
                        ): KNullableExpression<X> =
                            JavaToKotlinNullableExpression(
                                factory.newValue<X>(prop.toImmutableProp()) as ExpressionImplementor<X>
                            )
                    }
                ).toAst() as Expression<Any>
            }
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun <E : Any> setOptimisticLock(
        type: KClass<E>,
        behavior: UnloadedVersionBehavior,
        block: KSaveCommandPartialDsl.UpdateConditionContext<E>.() -> KNonNullExpression<Boolean>?
    ) {
        javaCommand = (javaCommand as SaveCommandImplementor).setEntityOptimisticLock(
            ImmutableType.get(type.java),
            behavior,
            updateCondition("The table provided by optimistic lock does not support join", block)
        )
    }

    override fun <E : Any> setUpdateWhere(
        type: KClass<E>,
        block: KSaveCommandPartialDsl.UpdateConditionContext<E>.() -> KNonNullExpression<Boolean>?
    ) {
        javaCommand = (javaCommand as SaveCommandImplementor).setEntityUpdateWhere(
            ImmutableType.get(type.java),
            updateCondition("The table provided by save update where does not support join", block)
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E : Any> updateCondition(
        disabledJoinReason: String,
        block: KSaveCommandPartialDsl.UpdateConditionContext<E>.() -> KNonNullExpression<Boolean>?
    ): UpdateCondition<Any, Table<Any>> =
        UpdateCondition { table, factory ->
            block(
                object : KSaveCommandPartialDsl.UpdateConditionContext<E> {
                    override val table: KNonNullTable<E> =
                        KNonNullTableExImpl(
                            if (table is TableProxy<*>) {
                                (table as TableProxy<E>).__unwrap()!!
                            } else {
                                table as TableImplementor<E>
                            },
                            disabledJoinReason
                        )

                    override fun <V : Any> newNonNull(prop: KProperty1<E, V>): KNonNullExpression<V> =
                        JavaToKotlinNonNullExpression(
                            factory.newValue<V>(prop.toImmutableProp()) as ExpressionImplementor<V>
                        )

                    override fun <V : Any> newNullable(prop: KProperty1<E, V?>): KNullableExpression<V> =
                        JavaToKotlinNullableExpression(
                            factory.newValue<V>(prop.toImmutableProp()) as ExpressionImplementor<V>
                        )
                }
            )?.toJavaPredicate()
        }

    override fun <E : Any> setPessimisticLock(entityType: KClass<E>, lock: Boolean) {
        javaCommand = javaCommand.setPessimisticLock(entityType.java, lock)
    }

    override fun setPessimisticLockAll() {
        javaCommand = javaCommand.setPessimisticLockAll()
    }

    override fun setAutoIdOnlyTargetCheckingAll() {
        javaCommand = javaCommand.setAutoIdOnlyTargetCheckingAll()
    }

    override fun setAutoIdOnlyTargetChecking(prop: KProperty1<*, *>) {
        javaCommand = javaCommand.setAutoIdOnlyTargetChecking(prop.toImmutableProp())
    }

    override fun setIdOnlyAsReferenceAll(asReference: Boolean) {
        javaCommand = javaCommand.setIdOnlyAsReferenceAll(asReference)
    }

    override fun setIdOnlyAsReference(prop: KProperty1<*, *>, asReference: Boolean) {
        javaCommand = javaCommand.setIdOnlyAsReference(prop.toImmutableProp(), asReference)
    }

    override fun setKeyOnlyAsReferenceAll() {
        javaCommand = javaCommand.setKeyOnlyAsReferenceAll()
    }

    override fun setKeyOnlyAsReference(prop: KProperty1<*, *>, asReference: Boolean) {
        javaCommand = javaCommand.setKeyOnlyAsReference(prop.toImmutableProp(), asReference)
    }

    override fun setDissociateAction(prop: KProperty1<*, *>, action: DissociateAction) {
        javaCommand = javaCommand.setDissociateAction(prop.toImmutableProp(), action)
    }

    override fun setTargetTransferMode(prop: KProperty1<*, *>, mode: TargetTransferMode) {
        javaCommand = javaCommand.setTargetTransferMode(prop.toImmutableProp(), mode)
    }

    override fun setTargetTransferModeAll(mode: TargetTransferMode) {
        javaCommand = javaCommand.setTargetTransferModeAll(mode)
    }

    override fun setTypeMatchMode(mode: TypeMatchMode) {
        javaCommand = javaCommand.setTypeMatchMode(mode)
    }

    override fun setAssociatedTypeMatchModeAll(mode: TypeMatchMode) {
        javaCommand = javaCommand.setAssociatedTypeMatchModeAll(mode)
    }

    override fun <E : Any> setAssociatedTypeMatchMode(entityType: KClass<E>, mode: TypeMatchMode) {
        javaCommand = javaCommand.setAssociatedTypeMatchMode(entityType.java, mode)
    }

    override fun setAssociatedTypeMatchMode(prop: KProperty1<*, *>, mode: TypeMatchMode) {
        javaCommand = javaCommand.setAssociatedTypeMatchMode(prop.toImmutableProp(), mode)
    }

    override fun setAssociatedTypeMatchMode(prop: ImmutableProp, mode: TypeMatchMode) {
        javaCommand = javaCommand.setAssociatedTypeMatchMode(prop, mode)
    }

    override fun setAssociatedTypeMatchMode(prop: TypedProp.Association<*, *>, mode: TypeMatchMode) {
        javaCommand = javaCommand.setAssociatedTypeMatchMode(prop, mode)
    }

    override fun setTypeChangeAllowed(allowed: Boolean) {
        javaCommand = javaCommand.setTypeChangeAllowed(allowed)
    }

    override fun setAssociatedTypeChangeAllowedAll(allowed: Boolean) {
        javaCommand = javaCommand.setAssociatedTypeChangeAllowedAll(allowed)
    }

    override fun <E : Any> setAssociatedTypeChangeAllowed(entityType: KClass<E>, allowed: Boolean) {
        javaCommand = javaCommand.setAssociatedTypeChangeAllowed(entityType.java, allowed)
    }

    override fun setAssociatedTypeChangeAllowed(prop: KProperty1<*, *>, allowed: Boolean) {
        javaCommand = javaCommand.setAssociatedTypeChangeAllowed(prop.toImmutableProp(), allowed)
    }

    override fun setAssociatedTypeChangeAllowed(prop: ImmutableProp, allowed: Boolean) {
        javaCommand = javaCommand.setAssociatedTypeChangeAllowed(prop, allowed)
    }

    override fun setAssociatedTypeChangeAllowed(prop: TypedProp.Association<*, *>, allowed: Boolean) {
        javaCommand = javaCommand.setAssociatedTypeChangeAllowed(prop, allowed)
    }

    override fun setDumbBatchAcceptable(acceptable: Boolean) {
        javaCommand = javaCommand.setDumbBatchAcceptable(acceptable)
    }

    override fun setSaveReturningEnabled(enabled: Boolean) {
        javaCommand = javaCommand.setSaveReturningEnabled(enabled)
    }

    override fun setSaveResultReadsAllProperties(readsAllProperties: Boolean) {
        javaCommand = javaCommand.setSaveResultReadsAllProperties(readsAllProperties)
    }

    override fun setConstraintViolationTranslatable(translatable: Boolean) {
        javaCommand = javaCommand.setConstraintViolationTranslatable(translatable)
    }

    override fun addExceptionTranslator(translator: ExceptionTranslator<*>?) {
        if (translator != null) {
            javaCommand = javaCommand.addExceptionTranslator(translator)
        }
    }

    override fun setDeleteMode(mode: DeleteMode) {
        javaCommand = javaCommand.setDeleteMode(mode)
    }

    override fun setMaxCommandJoinCount(count: Int) {
        javaCommand = javaCommand.setMaxCommandJoinCount(count)
    }

    override fun setTransactionRequired(required: Boolean) {
        javaCommand = javaCommand.setTransactionRequired(required)
    }

    override fun setEnabled(enabled: Boolean) {
        javaCommand = javaCommand.setDissociationLogicalDeleteEnabled(enabled)
    }
}
