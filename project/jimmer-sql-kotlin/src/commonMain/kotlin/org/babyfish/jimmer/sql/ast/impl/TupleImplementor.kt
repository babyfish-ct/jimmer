package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.compat.PlatformBiFunction
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9

// Only for performance optimization
interface TupleImplementor {

    fun size(): Int

    operator fun get(index: Int): Any?

    fun convert(block: PlatformBiFunction<Any?, Int, Any?>): TupleImplementor

    fun copyTo(arr: Array<Any?>, fromIndex: Int): Int {
        val size = size()
        for (i in 0 until size) {
            arr[fromIndex + i] = get(i)
        }
        return size
    }

    companion object {
        fun projection(tuples: Collection<TupleImplementor>, index: Int): Collection<Any?> {
            if (tuples.isEmpty()) {
                return emptyList()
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

internal fun tupleValueOf(arr: Array<Any?>): TupleImplementor {
    return when (arr.size) {
        0, 1 -> throw IllegalArgumentException("The `arr.length` must be greater than or equal to 2")
        2 -> Tuple2(arr[0], arr[1])
        3 -> Tuple3(arr[0], arr[1], arr[2])
        4 -> Tuple4(arr[0], arr[1], arr[2], arr[3])
        5 -> Tuple5(arr[0], arr[1], arr[2], arr[3], arr[4])
        6 -> Tuple6(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5])
        7 -> Tuple7(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6])
        8 -> Tuple8(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6], arr[7])
        9 -> Tuple9(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6], arr[7], arr[8])
        else -> LongTupleImpl(arr)
    }
}

private class LongTupleImpl(private val values: Array<Any?>) : TupleImplementor {
    override fun size(): Int = values.size
    override fun get(index: Int): Any? = values[index]
    override fun convert(block: PlatformBiFunction<Any?, Int, Any?>): TupleImplementor =
        LongTupleImpl(Array(values.size) { block.apply(values[it], it) })
}
