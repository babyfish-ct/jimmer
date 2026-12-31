package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.compat.PlatformPredicate

open class EntityIdPairsImpl(
    private val rows: Collection<ImmutableSpi>,
    prop: ImmutableProp,
    private val targetFilter: PlatformPredicate<ImmutableSpi>
) : IdPairs.Retain {

    private val propId: PropId

    private val sourceIdPropId: PropId

    private val targetIdProId: PropId

    private val isList: Boolean

    private var tuples: List<Tuple2<Any?, Any?>>? = null

    private var entries: List<Tuple2<Any?, Collection<Any?>>>? = null

    init {
        if (!prop.isAssociation(TargetLevel.ENTITY)) {
            throw IllegalArgumentException(
                "The property \"" +
                    prop +
                    "\" is not entity association property"
            )
        }
        propId = prop.id
        sourceIdPropId = org.babyfish.jimmer.meta.immutableTypeIdProp(prop.declaringType).id
        targetIdProId = org.babyfish.jimmer.meta.immutableTypeIdProp(prop.targetType!!).id
        isList = org.babyfish.jimmer.meta.immutablePropIsReferenceList(prop, TargetLevel.ENTITY)
    }

    constructor(rows: Collection<ImmutableSpi>, prop: ImmutableProp) :
        this(rows, prop, PlatformPredicate { true })

    @Suppress("UNCHECKED_CAST")
    override fun tuples(): Collection<Tuple2<Any?, Any?>> {
        tuples?.let { return it }
        val distinctTuples = linkedSetOf<Tuple2<Any?, Any?>>()
        for (row in rows) {
            val sourceId = row.__get(sourceIdPropId)
            val associatedValue = row.__get(propId)
            if (isList) {
                for (e in associatedValue as Collection<ImmutableSpi>) {
                    if (targetFilter.test(e)) {
                        val targetId = e.__get(targetIdProId)
                        distinctTuples.add(Tuple2(sourceId, targetId))
                    }
                }
            } else if (associatedValue != null && targetFilter.test(associatedValue as ImmutableSpi)) {
                val targetId = (associatedValue as ImmutableSpi).__get(targetIdProId)
                distinctTuples.add(Tuple2(sourceId, targetId))
            }
        }
        val result = distinctTuples.toList()
        tuples = result
        return result
    }

    @Suppress("UNCHECKED_CAST")
    override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> {
        entries?.let { return it }
        val result = mutableListOf<Tuple2<Any?, Collection<Any?>>>()
        for (row in rows) {
            val sourceId = row.__get(sourceIdPropId)
            val value = row.__get(propId)
            val targetIds: Collection<Any?>
            var includeEntry = true
            if (value == null) {
                targetIds = emptyList()
            } else if (isList) {
                val list = value as List<ImmutableSpi>
                val acceptedTargetIds = linkedSetOf<Any?>()
                for (target in list) {
                    if (targetFilter.test(target)) {
                        acceptedTargetIds.add(target.__get(targetIdProId))
                    }
                }
                if (acceptedTargetIds.isEmpty()) {
                    targetIds = emptyList()
                    includeEntry = list.isEmpty()
                } else if (acceptedTargetIds.size == 1) {
                    targetIds = listOf(acceptedTargetIds.iterator().next())
                } else {
                    targetIds = acceptedTargetIds.toList()
                }
            } else {
                val target = value as ImmutableSpi
                if (targetFilter.test(target)) {
                    targetIds = listOf(target.__get(targetIdProId))
                } else {
                    targetIds = emptyList()
                    includeEntry = false
                }
            }
            if (includeEntry) {
                result.add(Tuple2(sourceId, targetIds))
            }
        }
        val unmodifiable = result.toList()
        entries = unmodifiable
        return unmodifiable
    }

    override fun isEmpty(): Boolean =
        entries().isEmpty()

    override fun toString(): String =
        "EntityIdPairs" + entries()
}
