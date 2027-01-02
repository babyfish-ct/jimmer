package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator

open class SaveReturningUpsert(
    @JvmField val generatedIdProp: ImmutableProp?,
    @JvmField val sequenceIdGenerator: SequenceIdGenerator?,
    @JvmField val discriminatorGetter: PropertyGetter?,
    @JvmField val updateDiscriminator: Boolean,
    @JvmField val discriminatorGuardGetter: PropertyGetter?,
    @JvmField val nullGetters: List<PropertyGetter>,
    @JvmField val conflictGetters: List<PropertyGetter>,
    @JvmField val conflictPredicate: LogicalDeletedInfo?,
    @JvmField val assignments: List<SaveAssignment>,
    @JvmField val ignoreUpdate: Boolean,
    @JvmField val fakeUpdate: Boolean
)
