package org.babyfish.jimmer.sql.fetcher.impl

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.runtime.TupleCreator

internal class ColumnAccessors private constructor() {

    companion object {

        @JvmStatic
        fun get(row: Any?, index: Int, tupleCreator: TupleCreator<*>?): Any? {
            if (row == null) {
                return null
            }
            if (tupleCreator != null) {
                return (row as Array<Any?>)[index]
            }
            if (row is ImmutableSpi) {
                if (index != 0) {
                    throw IllegalArgumentException("Illegal index")
                }
                return row
            }
            if (row is TupleImplementor) {
                return when (row) {
                    is Tuple2<*, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple3<*, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple4<*, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple5<*, *, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        4 -> row._5
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple6<*, *, *, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        4 -> row._5
                        5 -> row._6
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple7<*, *, *, *, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        4 -> row._5
                        5 -> row._6
                        6 -> row._7
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple8<*, *, *, *, *, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        4 -> row._5
                        5 -> row._6
                        6 -> row._7
                        7 -> row._8
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    is Tuple9<*, *, *, *, *, *, *, *, *> -> when (index) {
                        0 -> row._1
                        1 -> row._2
                        2 -> row._3
                        3 -> row._4
                        4 -> row._5
                        5 -> row._6
                        6 -> row._7
                        7 -> row._8
                        8 -> row._9
                        else -> throw IllegalArgumentException("Illegal index")
                    }
                    else -> throw AssertionError("Internal bug")
                }
            }
            throw AssertionError("Internal bug")
        }

        @JvmStatic
        fun set(
            row: Any?,
            indexValueMap: Map<Int, Any?>,
            tupleCreator: TupleCreator<*>?
        ): Any? {
            if (row == null) {
                return null
            }
            if (tupleCreator != null) {
                val args = row as Array<Any?>
                for (e in indexValueMap.entries) {
                    args[e.key] = e.value
                }
                return tupleCreator.createTuple(args)
            }
            if (row is ImmutableSpi) {
                if (indexValueMap.size != 1 || !indexValueMap.containsKey(0)) {
                    throw IllegalArgumentException("Illegal indexValueMap")
                }
                return indexValueMap[0]
            }
            if (row is TupleImplementor) {
                return when (row) {
                    is Tuple2<*, *> -> Tuple2(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2
                    )
                    is Tuple3<*, *, *> -> Tuple3(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3
                    )
                    is Tuple4<*, *, *, *> -> Tuple4(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4
                    )
                    is Tuple5<*, *, *, *, *> -> Tuple5(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4,
                        if (indexValueMap.containsKey(4)) indexValueMap[4] else row._5
                    )
                    is Tuple6<*, *, *, *, *, *> -> Tuple6(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4,
                        if (indexValueMap.containsKey(4)) indexValueMap[4] else row._5,
                        if (indexValueMap.containsKey(5)) indexValueMap[5] else row._6
                    )
                    is Tuple7<*, *, *, *, *, *, *> -> Tuple7(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4,
                        if (indexValueMap.containsKey(4)) indexValueMap[4] else row._5,
                        if (indexValueMap.containsKey(5)) indexValueMap[5] else row._6,
                        if (indexValueMap.containsKey(6)) indexValueMap[6] else row._7
                    )
                    is Tuple8<*, *, *, *, *, *, *, *> -> Tuple8(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4,
                        if (indexValueMap.containsKey(4)) indexValueMap[4] else row._5,
                        if (indexValueMap.containsKey(5)) indexValueMap[5] else row._6,
                        if (indexValueMap.containsKey(6)) indexValueMap[6] else row._7,
                        if (indexValueMap.containsKey(7)) indexValueMap[7] else row._8
                    )
                    is Tuple9<*, *, *, *, *, *, *, *, *> -> Tuple9(
                        if (indexValueMap.containsKey(0)) indexValueMap[0] else row._1,
                        if (indexValueMap.containsKey(1)) indexValueMap[1] else row._2,
                        if (indexValueMap.containsKey(2)) indexValueMap[2] else row._3,
                        if (indexValueMap.containsKey(3)) indexValueMap[3] else row._4,
                        if (indexValueMap.containsKey(4)) indexValueMap[4] else row._5,
                        if (indexValueMap.containsKey(5)) indexValueMap[5] else row._6,
                        if (indexValueMap.containsKey(6)) indexValueMap[6] else row._7,
                        if (indexValueMap.containsKey(7)) indexValueMap[7] else row._8,
                        if (indexValueMap.containsKey(8)) indexValueMap[8] else row._9
                    )
                    else -> throw AssertionError("Internal bug")
                }
            }
            throw AssertionError("Internal bug")
        }
    }
}
