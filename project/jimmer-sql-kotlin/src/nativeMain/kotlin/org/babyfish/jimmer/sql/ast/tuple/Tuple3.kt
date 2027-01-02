package org.babyfish.jimmer.sql.ast.tuple

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.compat.PlatformBiFunction

actual data class Tuple3<T1, T2, T3> actual constructor(
    actual val _1: T1,
    actual val _2: T2,
    actual val _3: T3,
) : TupleImplementor {

    actual override fun size(): Int = 3

    actual override operator fun get(index: Int): Any? =
        when (index) {
            0 -> _1
            1 -> _2
            2 -> _3
            else -> throw IllegalArgumentException("Index out of range")
        }

    actual override fun convert(block: PlatformBiFunction<Any?, Int, Any?>): TupleImplementor =
        Tuple3(
            block.apply(_1, 0),
            block.apply(_2, 1),
            block.apply(_3, 2)
        )

    actual companion object {
        actual fun <T> projection1(tuples: Collection<Tuple3<T, *, *>>): Collection<T> =
            TupleImplementor.projection(tuples, 0) as Collection<T>

        actual fun <T> projection2(tuples: Collection<Tuple3<*, T, *>>): Collection<T> =
            TupleImplementor.projection(tuples, 1) as Collection<T>

        actual fun <T> projection3(tuples: Collection<Tuple3<*, *, T>>): Collection<T> =
            TupleImplementor.projection(tuples, 2) as Collection<T>
    }
}
