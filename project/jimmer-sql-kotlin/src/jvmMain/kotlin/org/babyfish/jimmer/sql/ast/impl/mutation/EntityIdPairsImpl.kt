package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashSet
import java.util.function.Predicate

open class EntityIdPairsImpl(
    private val rows: Collection<ImmutableSpi>,
    prop: ImmutableProp,
    private val targetFilter: Predicate<ImmutableSpi>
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
        sourceIdPropId = prop.declaringType.idProp.id
        targetIdProId = prop.targetType.idProp.id
        isList = prop.isReferenceList(TargetLevel.ENTITY)
    }

    constructor(rows: Collection<ImmutableSpi>, prop: ImmutableProp) :
        this(rows, prop, Predicate { true })

    @Suppress("UNCHECKED_CAST")
    override fun tuples(): Collection<Tuple2<Any?, Any?>> {
        tuples?.let { return it }
        val distinctTuples = LinkedHashSet<Tuple2<Any?, Any?>>()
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
        val result = Collections.unmodifiableList(ArrayList(distinctTuples))
        tuples = result
        return result
    }

    @Suppress("UNCHECKED_CAST")
    override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> {
        entries?.let { return it }
        val result = ArrayList<Tuple2<Any?, Collection<Any?>>>(rows.size)
        for (row in rows) {
            val sourceId = row.__get(sourceIdPropId)
            val value = row.__get(propId)
            val targetIds: Collection<Any?>
            var includeEntry = true
            if (value == null) {
                targetIds = Collections.emptyList()
            } else if (isList) {
                val list = value as List<ImmutableSpi>
                val acceptedTargetIds = LinkedHashSet<Any?>()
                for (target in list) {
                    if (targetFilter.test(target)) {
                        acceptedTargetIds.add(target.__get(targetIdProId))
                    }
                }
                if (acceptedTargetIds.isEmpty()) {
                    targetIds = Collections.emptyList()
                    includeEntry = list.isEmpty()
                } else if (acceptedTargetIds.size == 1) {
                    targetIds = Collections.singletonList(acceptedTargetIds.iterator().next())
                } else {
                    targetIds = Collections.unmodifiableSet(acceptedTargetIds)
                }
            } else {
                val target = value as ImmutableSpi
                if (targetFilter.test(target)) {
                    targetIds = Collections.singletonList(target.__get(targetIdProId))
                } else {
                    targetIds = Collections.emptyList()
                    includeEntry = false
                }
            }
            if (includeEntry) {
                result.add(Tuple2(sourceId, targetIds))
            }
        }
        val unmodifiable = Collections.unmodifiableList(result)
        entries = unmodifiable
        return unmodifiable
    }

    override fun isEmpty(): Boolean =
        entries().isEmpty()

    override fun toString(): String =
        "EntityIdPairs" + entries()
}
