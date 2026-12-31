package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.tuple.Tuple2

class TupleIdPairsImpl(
    tuples: Collection<Tuple2<Any?, Any?>>
) : IdPairs {

    private val tuples: Collection<Tuple2<Any?, Any?>> = tuples.toList()

    private var entries: Collection<Tuple2<Any?, Collection<Any?>>>? = null

    override fun tuples(): Collection<Tuple2<Any?, Any?>> = tuples

    override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> {
        val cached = entries
        if (cached != null) {
            return cached
        }
        val multiMap = linkedMapOf<Any?, MutableList<Any?>>()
        for (tuple in tuples) {
            multiMap.getOrPut(tuple._1) { mutableListOf() }.add(tuple._2)
        }
        val list = mutableListOf<Tuple2<Any?, Collection<Any?>>>()
        for ((key, value) in multiMap) {
            list.add(
                Tuple2<Any?, Collection<Any?>>(
                    key,
                    value.toList()
                )
            )
        }
        val result: Collection<Tuple2<Any?, Collection<Any?>>> = list.toList()
        entries = result
        return result
    }

    override fun isEmpty(): Boolean = tuples.isEmpty()

    override fun toString(): String = "TupleIdPairs" + tuples()
}
