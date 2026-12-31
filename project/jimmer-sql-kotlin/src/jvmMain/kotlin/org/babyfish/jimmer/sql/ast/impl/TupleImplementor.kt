package org.babyfish.jimmer.sql.ast.impl

import java.util.Collections
import java.util.function.BiFunction

// Only for performance optimization
interface TupleImplementor {

    fun size(): Int

    operator fun get(index: Int): Any?

    fun convert(block: BiFunction<Any?, Int, Any?>): TupleImplementor

    fun copyTo(arr: Array<Any?>, fromIndex: Int): Int {
        val size = size()
        for (i in 0 until size) {
            arr[fromIndex + i] = get(i)
        }
        return size
    }

    companion object {

        @JvmStatic
        fun projection(tuples: Collection<TupleImplementor>, index: Int): Collection<Any?> {
            if (tuples.isEmpty()) {
                return Collections.emptyList()
            }
            val tupleImplementor: TupleImplementor =
                if (tuples is List<*>) {
                    (tuples as List<TupleImplementor>)[0]
                } else {
                    tuples.iterator().next()
                }
            if (index < 0 || index >= tupleImplementor.size()) {
                throw IllegalArgumentException("Index out of range")
            }
            return TupleProjectionCollection(tuples, index)
        }
    }
}
