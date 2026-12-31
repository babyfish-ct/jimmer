package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior

class SaveReturning(
    @JvmField val ctx: SaveContext,
    @JvmField val shape: Shape,
    @JvmField val tableType: ImmutableType,
    @JvmField val kind: SaveReturningKind,
    @JvmField val matchMode: SaveReturningMatchMode,
    @JvmField val sourceValues: List<SaveReturningColumnValue>,
    @JvmField val updatedGetters: List<PropertyGetter>,
    @JvmField val updateCondition: SaveReturningUpdateCondition?,
    @JvmField val versionGetter: PropertyGetter?,
    @JvmField val idGetter: PropertyGetter?,
    @JvmField val matchGetters: List<PropertyGetter>,
    @JvmField val matchIndexes: List<Int>,
    @JvmField val returningGetters: List<PropertyGetter>,
    @JvmField val returningProps: List<ImmutableProp>,
    @JvmField val logicalDeletedIndex: Int,
    @JvmField val logicalDeletedInfo: LogicalDeletedInfo?,
    @JvmField val logicalDeletedBehavior: LogicalDeletedBehavior,
    @JvmField val update: SaveReturningUpdate?,
    @JvmField val upsert: SaveReturningUpsert?
) {

    fun executeInsert(entities: EntityCollection<DraftSpi>): IntArray =
        SaveReturningExecutor.executeInsert(this, entities)

    fun executeUpdate(entities: EntityCollection<DraftSpi>): IntArray =
        SaveReturningExecutor.executeUpdate(this, entities)

    fun executeUpsert(entities: EntityCollection<DraftSpi>): IntArray =
        SaveReturningExecutor.executeUpsert(this, entities)

    companion object {

        @JvmStatic
        fun forInsert(
            ctx: SaveContext,
            shape: Shape,
            entities: EntityCollection<DraftSpi>,
            tableType: ImmutableType,
            sequenceIdGenerator: SequenceIdGenerator?,
            generatedId: Boolean,
            insertedGetters: List<PropertyGetter>,
            discriminatorGetter: PropertyGetter?,
            defaultGetters: List<PropertyGetter>
        ): SaveReturning? =
            SaveReturningFactory.forInsert(
                ctx,
                shape,
                entities,
                tableType,
                sequenceIdGenerator,
                generatedId,
                insertedGetters,
                discriminatorGetter,
                defaultGetters
            )

        @JvmStatic
        fun forUpdate(
            ctx: SaveContext,
            shape: Shape,
            entities: EntityCollection<DraftSpi>,
            assignments: List<SaveAssignment>,
            discriminatorProp: ImmutableProp?,
            discriminatorGuardProp: ImmutableProp?,
            discriminatorGuardValue: Any?,
            nullGetters: List<PropertyGetter>,
            updateCondition: SaveReturningUpdateCondition?,
            keyProps: Set<ImmutableProp>?,
            updateWherePredicate: Predicate?,
            optimisticLockPredicate: Predicate?,
            versionGetter: PropertyGetter?,
            fakeUpdate: Boolean,
            forceOneByOne: Boolean
        ): SaveReturning? =
            SaveReturningFactory.forUpdate(
                ctx,
                shape,
                entities,
                assignments,
                discriminatorProp,
                discriminatorGuardProp,
                discriminatorGuardValue,
                nullGetters,
                updateCondition,
                keyProps,
                updateWherePredicate,
                optimisticLockPredicate,
                versionGetter,
                fakeUpdate,
                forceOneByOne
            )

        @JvmStatic
        fun forUpsert(
            ctx: SaveContext,
            batch: Batch<DraftSpi>,
            tableType: ImmutableType,
            generatedIdProp: ImmutableProp?,
            sequenceIdGenerator: SequenceIdGenerator?,
            insertedGetters: List<PropertyGetter>,
            discriminatorProp: ImmutableProp?,
            updateDiscriminator: Boolean,
            discriminatorGuardProp: ImmutableProp?,
            nullGetters: List<PropertyGetter>,
            conflictGetters: List<PropertyGetter>,
            conflictPredicate: LogicalDeletedInfo?,
            assignments: List<SaveAssignment>,
            ignoreUpdate: Boolean,
            updateWherePredicate: Predicate?,
            optimisticLockPredicate: Predicate?,
            versionGetter: PropertyGetter?,
            fakeUpdate: Boolean,
            forceOneByOne: Boolean
        ): SaveReturning? =
            SaveReturningFactory.forUpsert(
                ctx,
                batch,
                tableType,
                generatedIdProp,
                sequenceIdGenerator,
                insertedGetters,
                discriminatorProp,
                updateDiscriminator,
                discriminatorGuardProp,
                nullGetters,
                conflictGetters,
                conflictPredicate,
                assignments,
                ignoreUpdate,
                updateWherePredicate,
                optimisticLockPredicate,
                versionGetter,
                fakeUpdate,
                forceOneByOne
            )
    }
}
