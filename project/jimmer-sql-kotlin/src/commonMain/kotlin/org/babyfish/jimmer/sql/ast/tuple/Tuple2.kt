package org.babyfish.jimmer.sql.ast.tuple

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor

expect class Tuple2<T1, T2> : TupleImplementor {
    val _1: T1
    val _2: T2

    override fun size(): Int

    override operator fun get(index: Int): Any?

    override fun convert(block: org.babyfish.jimmer.sql.compat.PlatformBiFunction<Any?, Int, Any?>): TupleImplementor

    constructor(_1: T1, _2: T2)

    companion object {
        fun <K, V> toMap(tuples: Collection<Tuple2<K, V>>): Map<K, V>

        fun <K, V> toMultiMap(tuples: Collection<Tuple2<K, V>>): Map<K, List<V>>

        fun <T> projection1(tuples: Collection<Tuple2<T, *>>): Collection<T>

        fun <T> projection2(tuples: Collection<Tuple2<*, T>>): Collection<T>
    }
}
