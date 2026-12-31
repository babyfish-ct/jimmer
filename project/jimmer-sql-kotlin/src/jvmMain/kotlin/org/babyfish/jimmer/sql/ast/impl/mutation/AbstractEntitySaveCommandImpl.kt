package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.OneToOne
import org.babyfish.jimmer.sql.TargetTransferMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.Cfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ConnectionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ConstraintViolationTranslatableCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DeleteModeCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DissociationActionCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DissociationLogicalDeleteEnabledCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.DumbBatchAcceptableCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.ListNode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.MapNode
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.MaxCommandJoinCountCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.RootCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.SaveResultReadsAllPropertiesCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.SaveReturningEnabledCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TransactionRequiredCfg
import org.babyfish.jimmer.sql.ast.impl.mutation.AbstractCommandImpl.TypeMatchModeCfg
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.ast.mutation.AbstractEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveAssignmentExpression
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.UpsertMask
import org.babyfish.jimmer.sql.ast.mutation.VersionMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.IdOnlyTargetCheckingLevel
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.Objects
import java.util.function.Function

abstract class AbstractEntitySaveCommandImpl(
    cfg: Cfg
) : AbstractCommandImpl(cfg), AbstractEntitySaveCommand, SaveCommandImplementor {

    final override fun createOptions(): SaveOptions = OptionsImpl(this.cfg)

    class ModeCfg(prev: Cfg, mode: SaveMode?) : Cfg(prev) {

        @JvmField
        val mode: SaveMode = mode ?: SaveMode.UPSERT
    }

    class AssociatedModeCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableProp, AssociatedSaveMode>?

        @JvmField
        val defaultMode: AssociatedSaveMode

        constructor(prev: Cfg, defaultMode: AssociatedSaveMode?) : super(prev) {
            val p = prev.`as`(AssociatedModeCfg::class.java)
            mapNode = p?.mapNode
            this.defaultMode = defaultMode ?: AssociatedSaveMode.REPLACE
        }

        constructor(prev: Cfg, prop: ImmutableProp, mode: AssociatedSaveMode) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "Cannot specify the associated save mode for the property \"" +
                        prop +
                        "\" that is not an ORM association"
                )
            }
            val p = prev.`as`(AssociatedModeCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, mode)
            defaultMode = p?.defaultMode ?: AssociatedSaveMode.REPLACE
        }
    }

    class MatchByKeyCfg(prev: Cfg) : Cfg(prev)

    class KeyGroupsCfg(
        prev: Cfg,
        group: String?,
        keyProps: Collection<ImmutableProp?>
    ) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<ImmutableType?, Map<String, Set<ImmutableProp>>>

        init {
            val normalizedGroup = group ?: ""
            if (keyProps.isEmpty()) {
                throw IllegalArgumentException("keyProps cannot be empty")
            }
            var type: ImmutableType? = null
            val map = LinkedHashMap<String, Set<ImmutableProp>>()
            val set = LinkedHashSet<ImmutableProp>()
            for (prop in keyProps) {
                if (prop != null) {
                    if (prop.isId) {
                        throw IllegalArgumentException(
                            "'$prop' of key group \"$normalizedGroup\" cannot be key property because it is id property"
                        )
                    } else if (prop.isVersion) {
                        throw IllegalArgumentException(
                            "'$prop' of key group \"$normalizedGroup\" cannot be key property because it is version property"
                        )
                    } else if (!prop.isColumnDefinition) {
                        throw IllegalArgumentException(
                            "'$prop' of key group \"$normalizedGroup\"" +
                                " cannot be key property because it is not property with column definition"
                        )
                    }
                    if (type == null) {
                        type = prop.declaringType
                    } else if (type !== prop.declaringType) {
                        throw IllegalArgumentException(
                            "all key properties of key group \"$normalizedGroup\"must belong to one type"
                        )
                    }
                    set.add(prop)
                }
            }
            map[normalizedGroup] = set
            val p = prev.`as`(KeyGroupsCfg::class.java)
            mapNode = MapNode(p?.mapNode, type, map)
        }
    }

    class UpsertMaskCfg(prev: Cfg, mask: UpsertMask<*>?) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<ImmutableType, UpsertMask<*>>?

        init {
            val checkedMask = Objects.requireNonNull(mask, "mask cannot be null")!!
            val p = prev.`as`(UpsertMaskCfg::class.java)
            mapNode = MapNode(p?.mapNode, checkedMask.type, checkedMask)
        }
    }

    class VersionModeCfg(prev: Cfg, mode: VersionMode?) : Cfg(prev) {

        @JvmField
        val mode: VersionMode = Objects.requireNonNull(mode, "mode cannot be null")!!
    }

    class ForceMatchedUpdateCfg(prev: Cfg) : Cfg(prev)

    class ExactConflictTargetRequiredCfg(
        prev: Cfg,
        @JvmField val byKey: Boolean
    ) : Cfg(prev)

    class AssignmentCfg(
        prev: Cfg,
        prop: ImmutableProp,
        type: ImmutableType,
        expression: SaveAssignmentExpression<*, *, *>
    ) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<ImmutableProp, SaveAssignmentLambda>

        init {
            if (type !== prop.declaringType) {
                throw IllegalArgumentException(
                    "The table type does not match the declaring type of save assignment target \"" +
                        prop +
                        "\""
                )
            }
            validateAssignmentTarget(prop)
            val p = prev.`as`(AssignmentCfg::class.java)
            if (p != null && p.mapNode.containsKey(prop)) {
                throw IllegalArgumentException(
                    "The save assignment target \"$prop\" is configured more than once"
                )
            }
            mapNode = MapNode(
                p?.mapNode,
                prop,
                SaveAssignmentLambda(type, expression)
            )
        }
    }

    class ColumnAssignmentCfg(
        prev: Cfg,
        target: PropertyGetter,
        expression: SaveAssignmentExpression<*, *, *>
    ) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<PropertyGetter, SaveAssignmentLambda>

        init {
            validateAssignmentTarget(target.prop())
            val p = prev.`as`(ColumnAssignmentCfg::class.java)
            if (p != null && p.mapNode.containsKey(target)) {
                throw IllegalArgumentException(
                    "The save assignment column \"$target\" is configured more than once"
                )
            }
            mapNode = MapNode(
                p?.mapNode,
                target,
                SaveAssignmentLambda(target.prop().declaringType, expression)
            )
        }
    }

    class UpdateWhereCfg(
        prev: Cfg,
        type: ImmutableType,
        condition: UpdateCondition<*, *>?
    ) : Cfg(prev) {

        @JvmField
        val mapNode: MapNode<ImmutableType, TypedUpdateCondition>

        init {
            if (!type.isEntity) {
                throw IllegalArgumentException(
                    "Cannot set update where for the type \"" +
                        type +
                        "\" because it is not an entity"
                )
            }
            val checkedCondition = Objects.requireNonNull(condition, "condition cannot be null")!!
            val p = prev.`as`(UpdateWhereCfg::class.java)
            mapNode = MapNode(
                p?.mapNode,
                type,
                TypedUpdateCondition(type, checkedCondition)
            )
        }
    }

    class IdOnlyAutoCheckingCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableProp, Boolean>?

        @JvmField
        val defaultValue: Boolean

        constructor(prev: Cfg, defaultValue: Boolean) : super(prev) {
            val p = prev.`as`(IdOnlyAutoCheckingCfg::class.java)
            mapNode = p?.mapNode
            this.defaultValue = defaultValue
        }

        constructor(prev: Cfg, prop: ImmutableProp, lock: Boolean) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" is not association property"
                )
            }
            val p = prev.`as`(IdOnlyAutoCheckingCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, lock)
            defaultValue = p != null && p.defaultValue
        }
    }

    class IdOnlyAsReferenceCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableProp, Boolean>?

        @JvmField
        val defaultValue: Boolean

        constructor(prev: Cfg, defaultValue: Boolean) : super(prev) {
            val p = prev.`as`(IdOnlyAsReferenceCfg::class.java)
            mapNode = p?.mapNode
            this.defaultValue = defaultValue
        }

        constructor(prev: Cfg, prop: ImmutableProp, asReference: Boolean) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" is not association property"
                )
            }
            val p = prev.`as`(IdOnlyAsReferenceCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, asReference)
            defaultValue = p == null || p.defaultValue
        }
    }

    class KeyOnlyAsReferenceCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableProp, Boolean>?

        @JvmField
        val defaultValue: Boolean

        constructor(prev: Cfg, defaultValue: Boolean) : super(prev) {
            val p = prev.`as`(KeyOnlyAsReferenceCfg::class.java)
            mapNode = p?.mapNode
            this.defaultValue = defaultValue
        }

        constructor(prev: Cfg, prop: ImmutableProp, asReference: Boolean) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "The property \"" +
                        prop +
                        "\" is not association property"
                )
            }
            val p = prev.`as`(KeyOnlyAsReferenceCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, asReference)
            defaultValue = p != null && p.defaultValue
        }
    }

    class TargetTransferModeCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableProp, TargetTransferMode>?

        @JvmField
        val defaultMode: TargetTransferMode

        constructor(prev: Cfg, defaultMode: TargetTransferMode?) : super(prev) {
            val p = prev.`as`(TargetTransferModeCfg::class.java)
            mapNode = p?.mapNode
            this.defaultMode = defaultMode ?: TargetTransferMode.AUTO
        }

        constructor(prev: Cfg, prop: ImmutableProp, mode: TargetTransferMode) : super(prev) {
            val annotation = prop.associationAnnotation
            if (annotation is OneToOne) {
                val oneToOne = annotation
                if (oneToOne.mappedBy.isNotEmpty()) {
                    throw IllegalArgumentException(
                        "In order to set target transfer mode, the one-to-one property \"" +
                            prop +
                            "\" must be inverse property(mappedBy)"
                    )
                }
            } else if (annotation !is OneToMany) {
                throw IllegalArgumentException(
                    "Cannot set the target transfer mode of the property \"" +
                        prop +
                        "\" because it is neither one-to-one property and one-to-many property"
                )
            }
            val p = prev.`as`(TargetTransferModeCfg::class.java)
            mapNode = MapNode(p?.mapNode, prop, mode)
            defaultMode = p?.defaultMode ?: TargetTransferMode.AUTO
        }
    }

    class AssociatedTypeMatchModeCfg : Cfg {

        @JvmField
        val propMapNode: MapNode<ImmutableProp, TypeMatchMode>?

        @JvmField
        val typeMapNode: MapNode<ImmutableType, TypeMatchMode>?

        @JvmField
        val defaultMode: TypeMatchMode

        constructor(prev: Cfg, defaultMode: TypeMatchMode?) : super(prev) {
            val p = prev.`as`(AssociatedTypeMatchModeCfg::class.java)
            propMapNode = p?.propMapNode
            typeMapNode = p?.typeMapNode
            this.defaultMode = defaultMode ?: TypeMatchMode.AUTO
        }

        constructor(prev: Cfg, entityType: Class<*>, mode: TypeMatchMode?) : super(prev) {
            val type = ImmutableType.get(entityType)
            if (!type.isEntity) {
                throw IllegalArgumentException(
                    "Cannot set associated type match mode for the type \"" +
                        type +
                        "\" because it is not entity"
                )
            }
            val p = prev.`as`(AssociatedTypeMatchModeCfg::class.java)
            propMapNode = p?.propMapNode
            typeMapNode = MapNode(p?.typeMapNode, type, mode ?: TypeMatchMode.AUTO)
            defaultMode = p?.defaultMode ?: TypeMatchMode.AUTO
        }

        constructor(prev: Cfg, prop: ImmutableProp, mode: TypeMatchMode?) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "Cannot set associated type match mode for the property \"" +
                        prop +
                        "\" because it is not an ORM association"
                )
            }
            val p = prev.`as`(AssociatedTypeMatchModeCfg::class.java)
            propMapNode = MapNode(p?.propMapNode, prop, mode ?: TypeMatchMode.AUTO)
            typeMapNode = p?.typeMapNode
            defaultMode = p?.defaultMode ?: TypeMatchMode.AUTO
        }
    }

    class TypeChangeAllowedCfg(
        prev: Cfg,
        @JvmField val allowed: Boolean
    ) : Cfg(prev)

    class AssociatedTypeChangeAllowedCfg : Cfg {

        @JvmField
        val propMapNode: MapNode<ImmutableProp, Boolean>?

        @JvmField
        val typeMapNode: MapNode<ImmutableType, Boolean>?

        @JvmField
        val defaultValue: Boolean

        constructor(prev: Cfg, defaultValue: Boolean) : super(prev) {
            val p = prev.`as`(AssociatedTypeChangeAllowedCfg::class.java)
            propMapNode = p?.propMapNode
            typeMapNode = p?.typeMapNode
            this.defaultValue = defaultValue
        }

        constructor(prev: Cfg, entityType: Class<*>, allowed: Boolean) : super(prev) {
            val type = ImmutableType.get(entityType)
            if (!type.isEntity) {
                throw IllegalArgumentException(
                    "Cannot set associated type change behavior for the type \"" +
                        type +
                        "\" because it is not entity"
                )
            }
            val p = prev.`as`(AssociatedTypeChangeAllowedCfg::class.java)
            propMapNode = p?.propMapNode
            typeMapNode = MapNode(p?.typeMapNode, type, allowed)
            defaultValue = p != null && p.defaultValue
        }

        constructor(prev: Cfg, prop: ImmutableProp, allowed: Boolean) : super(prev) {
            if (!prop.isAssociation(TargetLevel.PERSISTENT)) {
                throw IllegalArgumentException(
                    "Cannot set associated type change behavior for the property \"" +
                        prop +
                        "\" because it is not an ORM association"
                )
            }
            val p = prev.`as`(AssociatedTypeChangeAllowedCfg::class.java)
            propMapNode = MapNode(p?.propMapNode, prop, allowed)
            typeMapNode = p?.typeMapNode
            defaultValue = p != null && p.defaultValue
        }
    }

    class PessimisticLockCfg : Cfg {

        @JvmField
        val mapNode: MapNode<ImmutableType, Boolean>?

        @JvmField
        val defaultValue: Boolean?

        constructor(prev: Cfg, defaultValue: Boolean) : super(prev) {
            val p = prev.`as`(PessimisticLockCfg::class.java)
            mapNode = p?.mapNode
            this.defaultValue = defaultValue
        }

        constructor(prev: Cfg, entityType: Class<*>, checking: Boolean) : super(prev) {
            val type = ImmutableType.get(entityType)
            val p = prev.`as`(PessimisticLockCfg::class.java)
            mapNode = MapNode(p?.mapNode, type, checking)
            defaultValue = p != null && p.defaultValue!!
        }
    }

    class OptimisticLockConditionCfg(
        prev: Cfg,
        type: ImmutableType,
        behavior: UnloadedVersionBehavior,
        condition: UpdateCondition<Any, Table<Any>>?
    ) : Cfg(prev) {

        @JvmField
        val behaviorMapNode: MapNode<ImmutableType, UnloadedVersionBehavior>

        @JvmField
        val conditionMapNode: MapNode<ImmutableType, UpdateCondition<Any, Table<Any>>>

        init {
            if (!type.isEntity) {
                throw IllegalArgumentException(
                    "Cannot set the optimistic lock condition for the type \"" +
                        type +
                        "\" because it is not entity"
                )
            }
            val checkedCondition = Objects.requireNonNull(condition, "condition cannot be null")!!
            val p = prev.`as`(OptimisticLockConditionCfg::class.java)
            behaviorMapNode = MapNode(p?.behaviorMapNode, type, behavior)
            conditionMapNode = MapNode(p?.conditionMapNode, type, checkedCondition)
        }
    }

    class ExceptionTranslatorCfg(
        prev: Cfg,
        translator: ExceptionTranslator<*>
    ) : Cfg(prev) {

        @JvmField
        val listNode: ListNode<ExceptionTranslator<*>>

        init {
            val p = prev.`as`(ExceptionTranslatorCfg::class.java)
            listNode = ListNode(p?.listNode, translator)
        }
    }

    class OptionsImpl(cfg: Cfg) : SaveOptions {

        override val sqlClient: JSqlClientImplementor

        private val argument: Any?

        private val con: Connection?

        override val mode: SaveMode

        private val associatedModeMap: Map<ImmutableProp, AssociatedSaveMode>

        private val associatedMode: AssociatedSaveMode

        override val deleteMode: DeleteMode

        override val maxCommandJoinCount: Int

        private val keyMatcherMap: Map<ImmutableType, KeyMatcher>

        private val keyMatchingTypes: Set<ImmutableType>

        private val upsertMaskMap: Map<ImmutableType, UpsertMask<*>>

        private val assignmentMap: Map<ImmutableProp, SaveAssignmentLambda>

        private val columnAssignmentMap: Map<PropertyGetter, SaveAssignmentLambda>

        private val updateWhereMap: Map<ImmutableType, TypedUpdateCondition>

        override val versionMode: VersionMode

        private val forceMatchedUpdate: Boolean

        private val exactConflictTargetRequired: Boolean

        private val keyBasedConflict: Boolean

        private val autoCheckingMap: Map<ImmutableProp, Boolean>

        private val autoCheckingAll: Boolean

        private val idOnlyAsReferenceMap: Map<ImmutableProp, Boolean>

        private val idOnlyAsReferenceAll: Boolean

        private val keyOnlyAsReferenceMap: Map<ImmutableProp, Boolean>

        private val keyOnlyAsReferenceAll: Boolean

        private val dissociateActionMap: Map<ImmutableProp, org.babyfish.jimmer.sql.DissociateAction>

        private val targetTransferModeMap: Map<ImmutableProp, TargetTransferMode>

        private val targetTransferModeAll: TargetTransferMode

        override val typeMatchMode: TypeMatchMode

        private val associatedTypeMatchModePropMap: Map<ImmutableProp, TypeMatchMode>

        private val associatedTypeMatchModeTypeMap: Map<ImmutableType, TypeMatchMode>

        private val associatedTypeMatchModeAll: TypeMatchMode

        private val typeChangeAllowed: Boolean

        private val associatedTypeChangeAllowedPropMap: Map<ImmutableProp, Boolean>

        private val associatedTypeChangeAllowedTypeMap: Map<ImmutableType, Boolean>

        private val associatedTypeChangeAllowedAll: Boolean

        private val pessimisticLockMap: Map<ImmutableType, Boolean>

        private val pessimisticLockAll: Boolean

        private val optimisticLockBehaviorMap: Map<ImmutableType, UnloadedVersionBehavior>

        private val optimisticLockConditionMap: Map<ImmutableType, UpdateCondition<Any, Table<Any>>>

        private val dumbBatchAcceptable: Boolean

        private val saveReturningEnabled: Boolean

        private val saveResultReadsAllProperties: Boolean

        private val constraintViolationTranslatable: Boolean

        override val exceptionTranslator: ExceptionTranslator<Exception>?

        private val transactionRequired: Boolean

        private val dissociationLogicalDeleteEnabled: Boolean

        init {
            val rootCfg = cfg.`as`(RootCfg::class.java)
            val connectionCfg = cfg.`as`(ConnectionCfg::class.java)
            val modeCfg = cfg.`as`(ModeCfg::class.java)
            val associatedModeCfg = cfg.`as`(AssociatedModeCfg::class.java)
            val deleteModeCfg = cfg.`as`(DeleteModeCfg::class.java)
            val maxCommandJoinCountCfg = cfg.`as`(MaxCommandJoinCountCfg::class.java)
            val keyPropsCfg = cfg.`as`(KeyGroupsCfg::class.java)
            val upsertMaskCfg = cfg.`as`(UpsertMaskCfg::class.java)
            val assignmentCfg = cfg.`as`(AssignmentCfg::class.java)
            val columnAssignmentCfg = cfg.`as`(ColumnAssignmentCfg::class.java)
            val updateWhereCfg = cfg.`as`(UpdateWhereCfg::class.java)
            val versionModeCfg = cfg.`as`(VersionModeCfg::class.java)
            val forceMatchedUpdateCfg = cfg.`as`(ForceMatchedUpdateCfg::class.java)
            val exactConflictTargetRequiredCfg = cfg.`as`(ExactConflictTargetRequiredCfg::class.java)
            val idOnlyAutoCheckingCfg = cfg.`as`(IdOnlyAutoCheckingCfg::class.java)
            val idOnlyAsReferenceCfg = cfg.`as`(IdOnlyAsReferenceCfg::class.java)
            val keyOnlyAsReferenceCfg = cfg.`as`(KeyOnlyAsReferenceCfg::class.java)
            val dissociationActionCfg = cfg.`as`(DissociationActionCfg::class.java)
            val targetTransferModeCfg = cfg.`as`(TargetTransferModeCfg::class.java)
            val typeMatchModeCfg = cfg.`as`(TypeMatchModeCfg::class.java)
            val associatedTypeMatchModeCfg = cfg.`as`(AssociatedTypeMatchModeCfg::class.java)
            val typeChangeAllowedCfg = cfg.`as`(TypeChangeAllowedCfg::class.java)
            val associatedTypeChangeAllowedCfg = cfg.`as`(AssociatedTypeChangeAllowedCfg::class.java)
            val pessimisticLockCfg = cfg.`as`(PessimisticLockCfg::class.java)
            val optimisticLockConditionCfg = cfg.`as`(OptimisticLockConditionCfg::class.java)
            val dumbBatchAcceptableCfg = cfg.`as`(DumbBatchAcceptableCfg::class.java)
            val saveReturningEnabledCfg = cfg.`as`(SaveReturningEnabledCfg::class.java)
            val saveResultReadsAllPropertiesCfg = cfg.`as`(SaveResultReadsAllPropertiesCfg::class.java)
            val constraintViolationTranslatableCfg = cfg.`as`(ConstraintViolationTranslatableCfg::class.java)
            val exceptionTranslatorCfg = cfg.`as`(ExceptionTranslatorCfg::class.java)
            val transactionRequiredCfg = cfg.`as`(TransactionRequiredCfg::class.java)
            val dissociationLogicalDeleteEnabledCfg = cfg.`as`(DissociationLogicalDeleteEnabledCfg::class.java)

            assert(rootCfg != null)
            sqlClient = rootCfg!!.sqlClient
            argument = rootCfg.argument
            con = connectionCfg?.con
            mode = modeCfg?.mode ?: SaveMode.UPSERT
            associatedModeMap = MapNode.toMap(associatedModeCfg, Function { it?.mapNode })
            associatedMode = associatedModeCfg?.defaultMode ?: AssociatedSaveMode.REPLACE
            deleteMode = deleteModeCfg?.mode ?: DeleteMode.AUTO
            maxCommandJoinCount = maxCommandJoinCountCfg?.maxCommandJoinCount
                ?: sqlClient.maxCommandJoinCount
            keyMatchingTypes = if (cfg.`as`(MatchByKeyCfg::class.java) != null) rootTypes()
            else Collections.emptySet()
            keyMatcherMap = buildKeyMatcherMap(
                MapNode.toMap(keyPropsCfg, Function { it?.mapNode })
            )
            upsertMaskMap = MapNode.toMap(upsertMaskCfg, Function { it?.mapNode })
            assignmentMap = MapNode.toMap(assignmentCfg, Function { it?.mapNode })
            columnAssignmentMap = MapNode.toMap(columnAssignmentCfg, Function { it?.mapNode })
            versionMode = versionModeCfg?.mode ?: VersionMode.OPTIMISTIC_LOCK
            if (versionMode != VersionMode.ASSIGNMENT) {
                val assignmentProps = LinkedHashSet<ImmutableProp>(assignmentMap.keys)
                for (getter in columnAssignmentMap.keys) {
                    assignmentProps.add(getter.prop())
                }
                for (prop in assignmentProps) {
                    if (prop.isVersion) {
                        throw IllegalArgumentException(
                            "The version property \"" + prop +
                                "\" can only be a save assignment target in ASSIGNMENT version mode"
                        )
                    }
                }
            }
            if (mode == SaveMode.INSERT_ONLY &&
                (assignmentMap.isNotEmpty() || columnAssignmentMap.isNotEmpty())
            ) {
                throw IllegalArgumentException(
                    "Save assignment expressions cannot be used with INSERT_ONLY mode"
                )
            }
            updateWhereMap = MapNode.toMap(updateWhereCfg, Function { it?.mapNode })
            forceMatchedUpdate = forceMatchedUpdateCfg != null
            exactConflictTargetRequired = exactConflictTargetRequiredCfg != null
            keyBasedConflict = exactConflictTargetRequiredCfg != null && exactConflictTargetRequiredCfg.byKey
            autoCheckingMap = MapNode.toMap(idOnlyAutoCheckingCfg, Function { it?.mapNode })
            autoCheckingAll = idOnlyAutoCheckingCfg != null && idOnlyAutoCheckingCfg.defaultValue
            idOnlyAsReferenceMap = MapNode.toMap(idOnlyAsReferenceCfg, Function { it?.mapNode })
            idOnlyAsReferenceAll = idOnlyAsReferenceCfg == null || idOnlyAsReferenceCfg.defaultValue
            keyOnlyAsReferenceMap = MapNode.toMap(keyOnlyAsReferenceCfg, Function { it?.mapNode })
            keyOnlyAsReferenceAll = keyOnlyAsReferenceCfg != null && keyOnlyAsReferenceCfg.defaultValue
            dissociateActionMap = MapNode.toMap(dissociationActionCfg, Function { it?.mapNode })
            targetTransferModeMap = MapNode.toMap(targetTransferModeCfg, Function { it?.mapNode })
            targetTransferModeAll = targetTransferModeCfg?.defaultMode ?: TargetTransferMode.AUTO
            typeMatchMode = typeMatchModeCfg?.mode ?: TypeMatchMode.AUTO
            associatedTypeMatchModePropMap =
                MapNode.toMap(associatedTypeMatchModeCfg, Function { it?.propMapNode })
            associatedTypeMatchModeTypeMap =
                MapNode.toMap(associatedTypeMatchModeCfg, Function { it?.typeMapNode })
            associatedTypeMatchModeAll =
                associatedTypeMatchModeCfg?.defaultMode ?: TypeMatchMode.AUTO
            typeChangeAllowed = typeChangeAllowedCfg?.allowed
                ?: sqlClient.isDefaultTypeChangeAllowed
            associatedTypeChangeAllowedPropMap =
                MapNode.toMap(associatedTypeChangeAllowedCfg, Function { it?.propMapNode })
            associatedTypeChangeAllowedTypeMap =
                MapNode.toMap(associatedTypeChangeAllowedCfg, Function { it?.typeMapNode })
            associatedTypeChangeAllowedAll =
                associatedTypeChangeAllowedCfg != null &&
                    associatedTypeChangeAllowedCfg.defaultValue
            pessimisticLockMap = MapNode.toMap(pessimisticLockCfg, Function { it?.mapNode })
            pessimisticLockAll = pessimisticLockCfg?.defaultValue ?: false
            optimisticLockBehaviorMap =
                MapNode.toMap(optimisticLockConditionCfg, Function { it?.behaviorMapNode })
            optimisticLockConditionMap =
                MapNode.toMap(optimisticLockConditionCfg, Function { it?.conditionMapNode })
            dumbBatchAcceptable = dumbBatchAcceptableCfg != null && dumbBatchAcceptableCfg.acceptable
            saveReturningEnabled = saveReturningEnabledCfg?.enabled
                ?: sqlClient.isDefaultSaveReturningEnabled
            saveResultReadsAllProperties = saveResultReadsAllPropertiesCfg?.readsAllProperties
                ?: sqlClient.isDefaultSaveResultReadsAllProperties
            constraintViolationTranslatable = constraintViolationTranslatableCfg?.translatable
                ?: sqlClient.isConstraintViolationTranslatable
            if (exceptionTranslatorCfg != null) {
                val defaultTranslator = sqlClient.exceptionTranslator
                val translators: Collection<ExceptionTranslator<*>>
                if (defaultTranslator == null) {
                    translators = ListNode.toList(exceptionTranslatorCfg, Function { it?.listNode })
                } else {
                    val list = ArrayList<ExceptionTranslator<*>>()
                    list.add(defaultTranslator)
                    list.addAll(
                        ListNode.toList(exceptionTranslatorCfg, Function { it?.listNode })
                    )
                    translators = list
                }
                exceptionTranslator = ExceptionTranslator.of(translators)
            } else {
                exceptionTranslator = sqlClient.exceptionTranslator
            }
            transactionRequired = transactionRequiredCfg?.required
                ?: sqlClient.isMutationTransactionRequired
            dissociationLogicalDeleteEnabled = dissociationLogicalDeleteEnabledCfg?.enabled
                ?: sqlClient.isDissociationLogicalDeleteEnabled
        }

        override val connection: Connection?
            get() = con

        override val triggers: Triggers?
            get() = if (sqlClient.triggerType == TriggerType.BINLOG_ONLY) null
            else sqlClient.triggers

        override fun getAssociatedMode(prop: ImmutableProp): AssociatedSaveMode =
            associatedModeMap[prop] ?: associatedMode

        override fun getKeyMatcher(type: ImmutableType): KeyMatcher =
            keyMatcherMap[type] ?: type.keyMatcher

        override fun getUpsertMask(type: ImmutableType): UpsertMask<*>? =
            upsertMaskMap[type]

        override fun getAssignment(prop: ImmutableProp): SaveAssignmentLambda? =
            assignmentMap[prop]

        override val assignments: Map<ImmutableProp, SaveAssignmentLambda>
            get() = assignmentMap

        override val columnAssignments: Map<PropertyGetter, SaveAssignmentLambda>
            get() = columnAssignmentMap

        override fun getUpdateWhere(type: ImmutableType): TypedUpdateCondition? =
            updateWhereMap[type]

        override val updateWheres: Map<ImmutableType, TypedUpdateCondition>
            get() = updateWhereMap

        override val isForceMatchedUpdate: Boolean
            get() = forceMatchedUpdate

        override fun isKeyMatchingRequired(type: ImmutableType): Boolean =
            keyMatchingTypes.contains(type)

        override fun isExactConflictTargetRequired(type: ImmutableType): Boolean =
            exactConflictTargetRequired || isKeyMatchingRequired(type)

        override fun isKeyBasedConflict(type: ImmutableType): Boolean =
            keyBasedConflict || isKeyMatchingRequired(type)

        override fun isAutoCheckingProp(prop: ImmutableProp): Boolean {
            if (autoCheckingMap[prop] == false) {
                return false
            }
            when (sqlClient.idOnlyTargetCheckingLevel) {
                IdOnlyTargetCheckingLevel.ALL -> return true
                IdOnlyTargetCheckingLevel.FAKE ->
                    if (!prop.isTargetForeignKeyReal(sqlClient.metadataStrategy)) {
                        return true
                    }
                else -> {}
            }
            return autoCheckingAll || autoCheckingMap[prop] == true
        }

        override fun isIdOnlyAsReference(prop: ImmutableProp?): Boolean {
            val value = if (prop == null) null else idOnlyAsReferenceMap[prop]
            if (value != null) {
                return value
            }
            return idOnlyAsReferenceAll
        }

        override fun isKeyOnlyAsReference(prop: ImmutableProp?): Boolean {
            val value = if (prop == null) null else keyOnlyAsReferenceMap[prop]
            if (value != null) {
                return value
            }
            return keyOnlyAsReferenceAll
        }

        override fun getDissociateAction(prop: ImmutableProp): org.babyfish.jimmer.sql.DissociateAction =
            dissociateActionMap[prop] ?: prop.dissociateAction

        override fun isTargetTransferable(prop: ImmutableProp): Boolean {
            val mode = targetTransferModeMap[prop] ?: targetTransferModeAll
            when (mode) {
                TargetTransferMode.ALLOWED -> return true
                TargetTransferMode.NOT_ALLOWED -> return false
                else -> {}
            }
            return when (prop.targetTransferMode) {
                TargetTransferMode.ALLOWED -> true
                TargetTransferMode.NOT_ALLOWED -> false
                else -> sqlClient.isTargetTransferable
            }
        }

        override fun getAssociatedTypeMatchMode(
            prop: ImmutableProp,
            targetType: ImmutableType
        ): TypeMatchMode {
            val matchMode = associatedTypeMatchModePropMap[prop]
            if (matchMode != null) {
                return matchMode
            }
            for (type in targetType.allTypes) {
                val m = associatedTypeMatchModeTypeMap[type]
                if (m != null) {
                    return m
                }
            }
            return associatedTypeMatchModeAll
        }

        override val isTypeChangeAllowed: Boolean
            get() = typeChangeAllowed

        override fun isAssociatedTypeChangeAllowed(
            prop: ImmutableProp,
            targetType: ImmutableType
        ): Boolean {
            val value = associatedTypeChangeAllowedPropMap[prop]
            if (value != null) {
                return value
            }
            for (type in targetType.allTypes) {
                val v = associatedTypeChangeAllowedTypeMap[type]
                if (v != null) {
                    return v
                }
            }
            return associatedTypeChangeAllowedAll
        }

        override fun isPessimisticLocked(type: ImmutableType): Boolean =
            pessimisticLockMap[type] ?: pessimisticLockAll

        override fun getUnloadedVersionBehavior(type: ImmutableType): UnloadedVersionBehavior =
            optimisticLockBehaviorMap[type] ?: UnloadedVersionBehavior.IGNORE

        override fun getOptimisticLockCondition(
            type: ImmutableType
        ): UpdateCondition<*, *>? = optimisticLockConditionMap[type]

        override val isBatchForbidden: Boolean
            get() = sqlClient.isBatchForbidden(dumbBatchAcceptable)

        override val isSaveReturningEnabled: Boolean
            get() = saveReturningEnabled

        override val isSaveResultReadsAllProperties: Boolean
            get() = saveResultReadsAllProperties

        override val isConstraintViolationTranslatable: Boolean
            get() = constraintViolationTranslatable

        override val isTransactionRequired: Boolean
            get() = transactionRequired

        override val isDissociationLogicalDeleteEnabled: Boolean
            get() = dissociationLogicalDeleteEnabled

        override fun hashCode(): Int = Objects.hash(
            sqlClient,
            argument,
            mode,
            associatedMode,
            associatedModeMap,
            assignmentMap,
            columnAssignmentMap,
            updateWhereMap,
            versionMode,
            forceMatchedUpdate,
            exactConflictTargetRequired,
            keyBasedConflict,
            targetTransferModeMap,
            targetTransferModeAll,
            typeMatchMode,
            associatedTypeMatchModePropMap,
            associatedTypeMatchModeTypeMap,
            associatedTypeMatchModeAll,
            typeChangeAllowed,
            associatedTypeChangeAllowedPropMap,
            associatedTypeChangeAllowedTypeMap,
            associatedTypeChangeAllowedAll,
            pessimisticLockMap,
            pessimisticLockAll,
            saveReturningEnabled,
            saveResultReadsAllProperties,
            deleteMode,
            keyMatcherMap,
            keyMatchingTypes,
            autoCheckingAll,
            autoCheckingMap,
            dissociateActionMap
        )

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is OptionsImpl) return false
            return sqlClient === other.sqlClient &&
                autoCheckingAll == other.autoCheckingAll &&
                associatedMode == other.associatedMode &&
                typeMatchMode == other.typeMatchMode &&
                associatedTypeMatchModeAll == other.associatedTypeMatchModeAll &&
                typeChangeAllowed == other.typeChangeAllowed &&
                associatedTypeChangeAllowedAll == other.associatedTypeChangeAllowedAll &&
                pessimisticLockAll == other.pessimisticLockAll &&
                saveReturningEnabled == other.saveReturningEnabled &&
                saveResultReadsAllProperties == other.saveResultReadsAllProperties &&
                versionMode == other.versionMode &&
                forceMatchedUpdate == other.forceMatchedUpdate &&
                exactConflictTargetRequired == other.exactConflictTargetRequired &&
                keyBasedConflict == other.keyBasedConflict &&
                mode == other.mode &&
                deleteMode == other.deleteMode &&
                Objects.equals(argument, other.argument) &&
                targetTransferModeMap == other.targetTransferModeMap &&
                targetTransferModeAll == other.targetTransferModeAll &&
                associatedTypeMatchModePropMap == other.associatedTypeMatchModePropMap &&
                associatedTypeMatchModeTypeMap == other.associatedTypeMatchModeTypeMap &&
                associatedTypeChangeAllowedPropMap == other.associatedTypeChangeAllowedPropMap &&
                associatedTypeChangeAllowedTypeMap == other.associatedTypeChangeAllowedTypeMap &&
                associatedModeMap == other.associatedModeMap &&
                assignmentMap == other.assignmentMap &&
                columnAssignmentMap == other.columnAssignmentMap &&
                updateWhereMap == other.updateWhereMap &&
                keyMatcherMap == other.keyMatcherMap &&
                keyMatchingTypes == other.keyMatchingTypes &&
                autoCheckingMap == other.autoCheckingMap &&
                dissociateActionMap == other.dissociateActionMap &&
                pessimisticLockMap == other.pessimisticLockMap
        }

        override fun toString(): String =
            "SaveOptions{" +
                "sqlClient=" + sqlClient +
                ", mode=" + mode +
                ", associatedMode=" + associatedMode +
                ", associatedModeMap=" + associatedModeMap +
                ", assignmentMap=" + assignmentMap +
                ", columnAssignmentMap=" + columnAssignmentMap +
                ", updateWhereMap=" + updateWhereMap +
                ", versionMode=" + versionMode +
                ", forceMatchedUpdate=" + forceMatchedUpdate +
                ", exactConflictTargetRequired=" + exactConflictTargetRequired +
                ", keyBasedConflict=" + keyBasedConflict +
                ", targetTransferableMap=" + targetTransferModeMap +
                ", targetTransferModeAll=" + targetTransferModeAll +
                ", typeMatchMode=" + typeMatchMode +
                ", associatedTypeMatchModePropMap=" + associatedTypeMatchModePropMap +
                ", associatedTypeMatchModeTypeMap=" + associatedTypeMatchModeTypeMap +
                ", associatedTypeMatchModeAll=" + associatedTypeMatchModeAll +
                ", typeChangeAllowed=" + typeChangeAllowed +
                ", associatedTypeChangeAllowedPropMap=" + associatedTypeChangeAllowedPropMap +
                ", associatedTypeChangeAllowedTypeMap=" + associatedTypeChangeAllowedTypeMap +
                ", associatedTypeChangeAllowedAll=" + associatedTypeChangeAllowedAll +
                ", pessimisticLockMap" + pessimisticLockMap +
                ", pessimisticLockAll" + pessimisticLockAll +
                ", saveReturningEnabled=" + saveReturningEnabled +
                ", saveResultReadsAllProperties=" + saveResultReadsAllProperties +
                ", deleteMode=" + deleteMode +
                ", keyMatcherMap=" + keyMatcherMap +
                ", keyMatchingTypes=" + keyMatchingTypes +
                ", autoCheckingMap=" + autoCheckingMap +
                ", autoCheckingAll=" + autoCheckingAll +
                ", dissociateActionMap=" + dissociateActionMap +
                ", optimisticLockConditionMap=" + optimisticLockConditionMap +
                '}'

        private fun rootTypes(): Set<ImmutableType> {
            val types = LinkedHashSet<ImmutableType>()
            val entities: Iterable<*> =
                if (argument is Iterable<*>) argument else Collections.singleton(argument)
            for (entity in entities) {
                types.add((entity as ImmutableSpi).__type())
            }
            return types
        }

        private fun buildKeyMatcherMap(
            map: Map<ImmutableType?, Map<String, Set<ImmutableProp>>>
        ): Map<ImmutableType, KeyMatcher> {
            if (map.isEmpty() && keyMatchingTypes.isEmpty()) {
                return Collections.emptyMap()
            }
            val keyMatcherMap = LinkedHashMap<ImmutableType, KeyMatcher>()
            for ((rawType, value) in map) {
                val type = rawType ?: throw NullPointerException()
                // Explicit root keys must not compete with annotated groups when matchByKey is requested.
                val groupMap: MutableMap<String, Set<ImmutableProp>> =
                    if (keyMatchingTypes.contains(type)) {
                        LinkedHashMap()
                    } else {
                        LinkedHashMap(type.keyMatcher.toMap())
                    }
                groupMap.putAll(value)
                keyMatcherMap[type] = KeyMatcher.of(type, groupMap)
            }
            for (keyMatchingType in keyMatchingTypes) {
                keyMatcherMap.computeIfAbsent(keyMatchingType) { type ->
                    val matcher = type.keyMatcher
                    if (matcher.toMap().size != 1) {
                        throw IllegalArgumentException(
                            "Cannot match entity type \"" + type +
                                "\" by key: expected exactly one key group, but found " +
                                matcher.toMap().size + ". Specify the key properties with setKeyProps"
                        )
                    }
                    matcher
                }
            }
            return keyMatcherMap
        }

        @Suppress("UNCHECKED_CAST")
        fun <T> getArument(): T = argument as T
    }

    companion object {

        @JvmStatic
        fun addForbiddenUpdateMask(cfg: Cfg, type: ImmutableType): Cfg {
            var newCfg = cfg
            val inheritanceInfo = type.inheritanceInfo
            if (inheritanceInfo != null && inheritanceInfo.strategy == InheritanceType.JOINED) {
                val rootType = inheritanceInfo.rootType
                newCfg = UpsertMaskCfg(
                    newCfg,
                    forbiddenUpdateMask(newCfg, rootType)
                )
                for (tableType in Operator.joinedTableTypes(rootType, type)) {
                    newCfg = UpsertMaskCfg(
                        newCfg,
                        forbiddenUpdateMask(newCfg, tableType)
                    )
                }
                return newCfg
            }
            return UpsertMaskCfg(newCfg, forbiddenUpdateMask(newCfg, type))
        }

        private fun forbiddenUpdateMask(cfg: Cfg, type: ImmutableType): UpsertMask<*> {
            val maskCfg = cfg.`as`(UpsertMaskCfg::class.java)
            var mask = MapNode.toMap(maskCfg, Function { it?.mapNode })[type]
            if (mask == null) {
                mask = UpsertMask.of(type.javaClass)
            }
            return mask.forbidUpdate()
        }
    }
}

private fun validateAssignmentTarget(prop: ImmutableProp) {
    if (!prop.isColumnDefinition || prop.isId || prop.isLogicalDeleted || prop.isDiscriminator) {
        throw IllegalArgumentException("The property \"$prop\" cannot be a save assignment target")
    }
}
