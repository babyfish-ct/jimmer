package org.babyfish.jimmer.sql.ast.tuple

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor

expect class Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9> : TupleImplementor {
    val _1: T1
    val _2: T2
    val _3: T3
    val _4: T4
    val _5: T5
    val _6: T6
    val _7: T7
    val _8: T8
    val _9: T9

    override fun size(): Int

    override operator fun get(index: Int): Any?

    override fun convert(block: org.babyfish.jimmer.sql.compat.PlatformBiFunction<Any?, Int, Any?>): TupleImplementor

    constructor(_1: T1, _2: T2, _3: T3, _4: T4, _5: T5, _6: T6, _7: T7, _8: T8, _9: T9)

    companion object {
        fun <T> projection1(tuples: Collection<Tuple9<T, *, *, *, *, *, *, *, *>>): Collection<T>

        fun <T> projection2(tuples: Collection<Tuple9<*, T, *, *, *, *, *, *, *>>): Collection<T>

        fun <T> projection3(tuples: Collection<Tuple9<*, *, T, *, *, *, *, *, *>>): Collection<T>

        fun <T> projection4(tuples: Collection<Tuple9<*, *, *, T, *, *, *, *, *>>): Collection<T>

        fun <T> projection5(tuples: Collection<Tuple9<*, *, *, *, T, *, *, *, *>>): Collection<T>

        fun <T> projection6(tuples: Collection<Tuple9<*, *, *, *, *, T, *, *, *>>): Collection<T>

        fun <T> projection7(tuples: Collection<Tuple9<*, *, *, *, *, *, T, *, *>>): Collection<T>

        fun <T> projection8(tuples: Collection<Tuple9<*, *, *, *, *, *, *, T, *>>): Collection<T>

        fun <T> projection9(tuples: Collection<Tuple9<*, *, *, *, *, *, *, *, T>>): Collection<T>
    }
}
