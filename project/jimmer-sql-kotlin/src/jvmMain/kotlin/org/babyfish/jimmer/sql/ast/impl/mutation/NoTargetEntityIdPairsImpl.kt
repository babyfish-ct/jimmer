package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2

class NoTargetEntityIdPairsImpl : IdPairs.Retain {

    private val entriesList: Collection<Tuple2<Any?, Collection<Any?>>>

    constructor(entities: Collection<ImmutableSpi>) {
        if (entities.isEmpty()) {
            this.entriesList = emptyList()
        } else {
            val entries = ArrayList<Tuple2<Any?, Collection<Any?>>>(entities.size)
            val type: ImmutableType = entities.iterator().next().__type()
            val idPropId = type.idProp.id
            for (entity in entities) {
                val sourceId = entity.__get(idPropId)
                entries.add(Tuple2(sourceId, emptyList<Any?>()))
            }
            this.entriesList = java.util.Collections.unmodifiableList(entries)
        }
    }

    constructor(idPairs: IdPairs) {
        val newEntries = ArrayList<Tuple2<Any?, Collection<Any?>>>(idPairs.entries().size)
        for (idTuple in idPairs.entries()) {
            newEntries.add(Tuple2(idTuple._1, emptyList<Any?>()))
        }
        this.entriesList = java.util.Collections.unmodifiableList(newEntries)
    }

    override fun tuples(): Collection<Tuple2<Any?, Any?>> {
        return emptyList()
    }

    override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> {
        return entriesList
    }

    override fun isEmpty(): Boolean {
        return false
    }

    override fun toString(): String {
        return "NoTargetEntityIdPairsImpl" + entries()
    }
}
