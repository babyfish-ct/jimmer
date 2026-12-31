package org.babyfish.jimmer.sql.ast.tuple

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.compat.PlatformBiFunction

actual data class Tuple2<T1, T2> actual constructor(
    actual val _1: T1,
    actual val _2: T2,
) : TupleImplementor {

    actual override fun size(): Int = 2

    actual override operator fun get(index: Int): Any? =
        when (index) {
            0 -> _1
            1 -> _2
            else -> throw IllegalArgumentException("Index out of range")
        }

    actual override fun convert(block: PlatformBiFunction<Any?, Int, Any?>): TupleImplementor =
        Tuple2(
            block.apply(_1, 0),
            block.apply(_2, 1)
        )

    actual companion object {
        actual fun <K, V> toMap(tuples: Collection<Tuple2<K, V>>): Map<K, V> =
            tuples.associateBy({ it._1 }, { it._2 })

        actual fun <K, V> toMultiMap(tuples: Collection<Tuple2<K, V>>): Map<K, List<V>> =
            tuples.groupBy({ it._1 }, { it._2 })

        actual fun <T> projection1(tuples: Collection<Tuple2<T, *>>): Collection<T> =
            TupleImplementor.projection(tuples, 0) as Collection<T>

        actual fun <T> projection2(tuples: Collection<Tuple2<*, T>>): Collection<T> =
            TupleImplementor.projection(tuples, 1) as Collection<T>
    }
}
