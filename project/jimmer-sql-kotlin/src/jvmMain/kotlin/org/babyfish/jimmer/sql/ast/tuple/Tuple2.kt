package org.babyfish.jimmer.sql.ast.tuple

import java.beans.ConstructorProperties
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import java.util.function.BiFunction
import java.util.function.Function

actual data class Tuple2<T1, T2> @ConstructorProperties("_1", "_2") actual constructor(
    actual val _1: T1,
    actual val _2: T2
) : TupleImplementor {

    actual override fun size(): Int = 2

    actual override operator fun get(index: Int): Any? =
        when (index) {
            0 -> _1
            1 -> _2
            else -> throw IllegalArgumentException("Index must between 0 and ${size() - 1}")
        }

    actual override fun convert(block: BiFunction<Any?, Int, Any?>): TupleImplementor =
        Tuple2(
            block.apply(_1, 0),
            block.apply(_2, 1),
        )

    actual companion object {

        /**
         * Shortcut method only for java, java8 stream API is too complex
         */
        @JvmStatic
        actual fun <K, V> toMap(tuples: Collection<Tuple2<K, V>>): Map<K, V> =
            tuples.associateBy({
                it._1
            }) {
                it._2
            }

        /**
         * Shortcut method only for java, java8 stream API is too complex
         */
        @JvmStatic
        fun <K, T, V> toMap(
            tuples: Collection<Tuple2<K, T>>,
            valueMapper: Function<T, V>
        ): Map<K, V> =
            tuples.associateBy({
                it._1
            }) {
                valueMapper.apply(it._2)
            }

        /**
         * Shortcut method only for java, java8 stream API is too complex
         */
        @JvmStatic
        actual fun <K, V> toMultiMap(
            tuples: Collection<Tuple2<K, V>>
        ): Map<K, List<V>> =
            tuples.groupBy({
                it._1
            }) {
                it._2
            }

        /**
         * Shortcut method only for java, java8 stream API is too complex
         */
        @JvmStatic
        fun <K, T, V> toMultiMap(
            tuples: Collection<Tuple2<K, T>>,
            valueMapper: Function<T, V>
        ): Map<K, List<V>> =
            tuples.groupBy({
                it._1
            }) {
                valueMapper.apply(it._2)
            }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        actual fun <T> projection1(tuples: Collection<Tuple2<T, *>>) : Collection<T> =
            TupleImplementor.projection(tuples, 0) as Collection<T>

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        actual fun <T> projection2(tuples: Collection<Tuple2<*, T>>) : Collection<T> =
            TupleImplementor.projection(tuples, 1) as Collection<T>
    }
}
