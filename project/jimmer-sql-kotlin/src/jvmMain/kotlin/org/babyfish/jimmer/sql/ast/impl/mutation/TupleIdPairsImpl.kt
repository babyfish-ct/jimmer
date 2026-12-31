package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap

class TupleIdPairsImpl(
    tuples: Collection<Tuple2<Any?, Any?>>
) : IdPairs {

    private val tuples: Collection<Tuple2<Any?, Any?>> =
        Collections.unmodifiableCollection<Tuple2<Any?, Any?>>(tuples)

    private var entries: Collection<Tuple2<Any?, Collection<Any?>>>? = null

    override fun tuples(): Collection<Tuple2<Any?, Any?>> = tuples

    override fun entries(): Collection<Tuple2<Any?, Collection<Any?>>> {
        val cached = entries
        if (cached != null) {
            return cached
        }
        val multiMap = LinkedHashMap<Any?, MutableList<Any?>>()
        for (tuple in tuples) {
            multiMap.getOrPut(tuple._1) { ArrayList() }.add(tuple._2)
        }
        val list = ArrayList<Tuple2<Any?, Collection<Any?>>>(multiMap.size)
        for ((key, value) in multiMap) {
            list.add(
                Tuple2<Any?, Collection<Any?>>(
                    key,
                    Collections.unmodifiableList(value)
                )
            )
        }
        val result: Collection<Tuple2<Any?, Collection<Any?>>> =
            Collections.unmodifiableCollection<Tuple2<Any?, Collection<Any?>>>(list)
        entries = result
        return result
    }

    override fun isEmpty(): Boolean = tuples.isEmpty()

    override fun toString(): String = "TupleIdPairs" + tuples()
}
