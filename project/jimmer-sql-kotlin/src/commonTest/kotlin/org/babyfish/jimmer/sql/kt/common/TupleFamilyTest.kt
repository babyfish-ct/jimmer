package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.ast.tuple.map
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class TupleFamilyTest {

    @Test
    fun testTuple2DuplicateKeysToMapAndMultiMap() {
        val tuples = listOf(Tuple2("a", 1), Tuple2("a", 2), Tuple2("b", 3))
        assertEquals(mapOf("a" to 2, "b" to 3), Tuple2.toMap(tuples))
        assertEquals(mapOf("a" to listOf(1, 2), "b" to listOf(3)), Tuple2.toMultiMap(tuples))
        assertEquals(emptyMap<String, Int>(), Tuple2.toMap<String, Int>(emptyList()))
        assertEquals(emptyMap<String, List<Int>>(), Tuple2.toMultiMap<String, Int>(emptyList()))
    }

    @Test
    fun testTuple2ProjectionEmptyAndDuplicates() {
        assertEquals(emptyList(), Tuple2.projection1(emptyList<Tuple2<String, Int>>()).toList())
        assertEquals(emptyList(), Tuple2.projection2(emptyList<Tuple2<String, Int>>()).toList())
        val tuples = listOf(Tuple2("a", 1), Tuple2("a", 2))
        assertEquals(listOf("a", "a"), Tuple2.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple2.projection2(tuples).toList())
    }

    @Test
    fun testTuple2ConvertAndMap() {
        val tuple = Tuple2("a", 1)
        val converted = tuple.convert { value, index -> if (index == 0) "x" else 9 }.let { it as Tuple2<*, *> }
        assertEquals("x", converted._1)
        assertEquals(9, converted._2)
        assertEquals("a1", tuple.map { a, b -> "$a$b" })
    }

    @Test
    fun testTuple4ShapeAndProjections() {
        val tuples = listOf(
            Tuple4("a", 1, true, 10L),
            Tuple4("b", 2, false, 20L)
        )
        val tuple = tuples[0]
        assertEquals(4, tuple.size())
        assertEquals("a", tuple._1)
        assertEquals(1, tuple._2)
        assertEquals(true, tuple._3)
        assertEquals(10L, tuple._4)
        assertEquals(20L, tuples[1][3])
        assertFailsWith<IllegalArgumentException> { tuple[4] }
        assertEquals(listOf("a", "b"), Tuple4.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple4.projection2(tuples).toList())
        assertEquals(listOf(true, false), Tuple4.projection3(tuples).toList())
        assertEquals(listOf(10L, 20L), Tuple4.projection4(tuples).toList())
        assertEquals("a1true10", tuple.map { a, b, c, d -> "$a$b$c$d" })
    }

    @Test
    fun testTuple4Convert() {
        val converted = Tuple4(1, 2, 3, 4).convert { value, index -> (value as Int) + index }.let { it as Tuple4<*, *, *, *> }
        assertEquals(listOf(1, 3, 5, 7), listOf(converted._1, converted._2, converted._3, converted._4))
        assertEquals(4, converted.size())
        assertEquals(7, converted[3])
    }

    @Test
    fun testTuple5ShapeAndProjections() {
        val tuples = listOf(
            Tuple5("a", 1, true, "x", 10),
            Tuple5("b", 2, false, "y", 20)
        )
        val tuple = tuples[0]
        assertEquals(5, tuple.size())
        assertEquals("a", tuple._1)
        assertEquals(1, tuple._2)
        assertEquals(true, tuple._3)
        assertEquals("x", tuple._4)
        assertEquals(10, tuple._5)
        assertEquals(20, tuples[1][4])
        assertFailsWith<IllegalArgumentException> { tuple[5] }
        assertEquals(listOf("a", "b"), Tuple5.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple5.projection2(tuples).toList())
        assertEquals(listOf(true, false), Tuple5.projection3(tuples).toList())
        assertEquals(listOf("x", "y"), Tuple5.projection4(tuples).toList())
        assertEquals(listOf(10, 20), Tuple5.projection5(tuples).toList())
        assertEquals("a1truex10", tuple.map { a, b, c, d, e -> "$a$b$c$d$e" })
    }

    @Test
    fun testTuple5Convert() {
        val converted = Tuple5(1, 2, 3, 4, 5).convert { value, index -> (value as Int) * (index + 1) }.let { it as Tuple5<*, *, *, *, *> }
        assertEquals(listOf(1, 4, 9, 16, 25), listOf(converted._1, converted._2, converted._3, converted._4, converted._5))
        assertFailsWith<IllegalArgumentException> { converted[5] }
    }

    @Test
    fun testTuple6ShapeAndProjections() {
        val tuples = listOf(
            Tuple6("a", 1, true, "x", 10, 'c'),
            Tuple6("b", 2, false, "y", 20, 'd')
        )
        val tuple = tuples[0]
        assertEquals(6, tuple.size())
        assertEquals("a", tuple._1)
        assertEquals(1, tuple._2)
        assertEquals(true, tuple._3)
        assertEquals("x", tuple._4)
        assertEquals(10, tuple._5)
        assertEquals('c', tuple._6)
        assertEquals('d', tuples[1][5])
        assertFailsWith<IllegalArgumentException> { tuple[6] }
        assertEquals(listOf("a", "b"), Tuple6.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple6.projection2(tuples).toList())
        assertEquals(listOf(true, false), Tuple6.projection3(tuples).toList())
        assertEquals(listOf("x", "y"), Tuple6.projection4(tuples).toList())
        assertEquals(listOf(10, 20), Tuple6.projection5(tuples).toList())
        assertEquals(listOf('c', 'd'), Tuple6.projection6(tuples).toList())
        assertEquals("a1truex10c", tuple.map { a, b, c, d, e, f -> "$a$b$c$d$e$f" })
    }

    @Test
    fun testTuple6Convert() {
        val converted = Tuple6(1, 2, 3, 4, 5, 6).convert { value, index -> (value as Int) + index * 10 }.let { it as Tuple6<*, *, *, *, *, *> }
        assertEquals(listOf(1, 12, 23, 34, 45, 56), listOf(converted._1, converted._2, converted._3, converted._4, converted._5, converted._6))
    }

    @Test
    fun testTuple7ShapeAndProjections() {
        val tuples = listOf(
            Tuple7("a", 1, true, "x", 10, 'c', 100L),
            Tuple7("b", 2, false, "y", 20, 'd', 200L)
        )
        val tuple = tuples[0]
        assertEquals(7, tuple.size())
        assertEquals("a", tuple._1)
        assertEquals(100L, tuple._7)
        assertEquals(200L, tuples[1][6])
        assertFailsWith<IllegalArgumentException> { tuple[7] }
        assertEquals(listOf("a", "b"), Tuple7.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple7.projection2(tuples).toList())
        assertEquals(listOf(true, false), Tuple7.projection3(tuples).toList())
        assertEquals(listOf("x", "y"), Tuple7.projection4(tuples).toList())
        assertEquals(listOf(10, 20), Tuple7.projection5(tuples).toList())
        assertEquals(listOf('c', 'd'), Tuple7.projection6(tuples).toList())
        assertEquals(listOf(100L, 200L), Tuple7.projection7(tuples).toList())
        assertEquals("a1truex10c100", tuple.map { a, b, c, d, e, f, g -> "$a$b$c$d$e$f$g" })
    }

    @Test
    fun testTuple7Convert() {
        val converted = Tuple7(1, 2, 3, 4, 5, 6, 7).convert { value, index -> (value as Int) * (index + 1) }.let { it as Tuple7<*, *, *, *, *, *, *> }
        assertEquals(listOf(1, 4, 9, 16, 25, 36, 49), listOf(converted._1, converted._2, converted._3, converted._4, converted._5, converted._6, converted._7))
    }

    @Test
    fun testTuple8ShapeAndProjections() {
        val tuples = listOf(
            Tuple8("a", 1, true, "x", 10, 'c', 100L, 1.5),
            Tuple8("b", 2, false, "y", 20, 'd', 200L, 2.5)
        )
        val tuple = tuples[0]
        assertEquals(8, tuple.size())
        assertEquals("a", tuple._1)
        assertEquals(1.5, tuple._8)
        assertEquals(2.5, tuples[1][7])
        assertFailsWith<IllegalArgumentException> { tuple[8] }
        assertEquals(listOf("a", "b"), Tuple8.projection1(tuples).toList())
        assertEquals(listOf(1, 2), Tuple8.projection2(tuples).toList())
        assertEquals(listOf(true, false), Tuple8.projection3(tuples).toList())
        assertEquals(listOf("x", "y"), Tuple8.projection4(tuples).toList())
        assertEquals(listOf(10, 20), Tuple8.projection5(tuples).toList())
        assertEquals(listOf('c', 'd'), Tuple8.projection6(tuples).toList())
        assertEquals(listOf(100L, 200L), Tuple8.projection7(tuples).toList())
        assertEquals(listOf(1.5, 2.5), Tuple8.projection8(tuples).toList())
        assertEquals("a1truex10c1001.5", tuple.map { a, b, c, d, e, f, g, h -> "$a$b$c$d$e$f$g$h" })
    }

    @Test
    fun testTuple8Convert() {
        val converted = Tuple8(1, 2, 3, 4, 5, 6, 7, 8).convert { value, index -> (value as Int) + index }.let { it as Tuple8<*, *, *, *, *, *, *, *> }
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), listOf(converted._1, converted._2, converted._3, converted._4, converted._5, converted._6, converted._7, converted._8))
    }

    @Test
    fun testTuple9ProjectionsAndConvert() {
        val tuples = listOf(Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9))
        assertEquals(listOf(1), Tuple9.projection1(listOf(Tuple9(1, 0, 0, 0, 0, 0, 0, 0, 0))).toList())
        assertEquals(listOf(2), Tuple9.projection2(listOf(Tuple9(0, 2, 0, 0, 0, 0, 0, 0, 0))).toList())
        assertEquals(listOf(3), Tuple9.projection3(listOf(Tuple9(0, 0, 3, 0, 0, 0, 0, 0, 0))).toList())
        assertEquals(listOf(4), Tuple9.projection4(listOf(Tuple9(0, 0, 0, 4, 0, 0, 0, 0, 0))).toList())
        assertEquals(listOf(5), Tuple9.projection5(listOf(Tuple9(0, 0, 0, 0, 5, 0, 0, 0, 0))).toList())
        assertEquals(listOf(6), Tuple9.projection6(listOf(Tuple9(0, 0, 0, 0, 0, 6, 0, 0, 0))).toList())
        assertEquals(listOf(7), Tuple9.projection7(listOf(Tuple9(0, 0, 0, 0, 0, 0, 7, 0, 0))).toList())
        assertEquals(listOf(8), Tuple9.projection8(listOf(Tuple9(0, 0, 0, 0, 0, 0, 0, 8, 0))).toList())
        assertEquals(listOf(9), Tuple9.projection9(listOf(Tuple9(0, 0, 0, 0, 0, 0, 0, 0, 9))).toList())
        val converted = tuples[0].convert { value, index -> (value as Int) * 2 }.let { it as Tuple9<*, *, *, *, *, *, *, *, *> }
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16, 18), (0 until 9).map { converted[it] })
    }

    @Test
    fun testTupleEqualsHashCodeAndToString() {
        val a = Tuple4(1, "a", true, 2L)
        val b = Tuple4(1, "a", true, 2L)
        val c = Tuple4(1, "a", false, 2L)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertEquals(a.toString(), b.toString())
        val tuple5 = Tuple5(1, 2, 3, 4, 5)
        assertEquals(tuple5, Tuple5(1, 2, 3, 4, 5))
        assertNotEquals(tuple5, Tuple5(1, 2, 3, 4, 6))
        val tuple6 = Tuple6(1, 2, 3, 4, 5, 6)
        assertEquals(tuple6, Tuple6(1, 2, 3, 4, 5, 6))
        val tuple7 = Tuple7(1, 2, 3, 4, 5, 6, 7)
        assertEquals(tuple7, Tuple7(1, 2, 3, 4, 5, 6, 7))
        val tuple8 = Tuple8(1, 2, 3, 4, 5, 6, 7, 8)
        assertEquals(tuple8, Tuple8(1, 2, 3, 4, 5, 6, 7, 8))
        val tuple9 = Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9)
        assertEquals(tuple9, Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9))
    }

    @Test
    fun testTupleCopyToSizes() {
        val target = arrayOfNulls<Any?>(10)
        assertEquals(4, Tuple4(1, 2, 3, 4).copyTo(target, 0))
        assertEquals(5, Tuple5(1, 2, 3, 4, 5).copyTo(target, 4))
        assertEquals(6, Tuple6(1, 2, 3, 4, 5, 6).copyTo(target, 0))
        assertEquals(7, Tuple7(1, 2, 3, 4, 5, 6, 7).copyTo(target, 0))
        assertEquals(8, Tuple8(1, 2, 3, 4, 5, 6, 7, 8).copyTo(target, 0))
        assertEquals(9, Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9).copyTo(target, 0))
        assertEquals(9, (Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9) as TupleImplementor).size())
    }

    @Test
    fun testTupleProjectionOutOfRange() {
        val tuples = listOf(Tuple4(1, 2, 3, 4))
        assertFailsWith<IllegalArgumentException> { TupleImplementor.projection(tuples, -1) }
        assertFailsWith<IllegalArgumentException> { TupleImplementor.projection(tuples, 4) }
        assertEquals(emptyList(), TupleImplementor.projection(emptyList<TupleImplementor>(), 0).toList())
    }

    @Test
    fun testTuple2MapAndConvertTypes() {
        val tuple = Tuple2(10L, "x")
        assertEquals("10:x", tuple.map { a, b -> "$a:$b" })
        val converted = tuple.convert { value, index -> if (index == 0) (value as Long) + 1 else value }.let { it as Tuple2<*, *> }
        assertEquals(11L, converted._1)
        assertEquals("x", converted._2)
        assertEquals(2, converted.size())
        assertFailsWith<IllegalArgumentException> { converted[2] }
    }

    @Test
    fun testTuple3MapAndConvert() {
        val tuple = Tuple3("a", 2L, true)
        assertEquals("a2true", tuple.map { a, b, c -> "$a$b$c" })
        val converted = tuple.convert { value, index -> if (index == 1) (value as Long) + 1 else value }.let { it as Tuple3<*, *, *> }
        assertEquals(3L, converted._2)
        assertEquals(3, converted.size())
        assertFailsWith<IllegalArgumentException> { converted[3] }
    }

    @Test
    fun testTupleCompanionProjectionsEmpty() {
        assertEquals(emptyList(), Tuple3.projection1(emptyList<Tuple3<String, Int, Boolean>>()).toList())
        assertEquals(emptyList(), Tuple4.projection4(emptyList<Tuple4<Int, Int, Int, String>>()).toList())
        assertEquals(emptyList(), Tuple5.projection5(emptyList<Tuple5<Int, Int, Int, Int, String>>()).toList())
        assertEquals(emptyList(), Tuple6.projection6(emptyList<Tuple6<Int, Int, Int, Int, Int, String>>()).toList())
        assertEquals(emptyList(), Tuple7.projection7(emptyList<Tuple7<Int, Int, Int, Int, Int, Int, String>>()).toList())
        assertEquals(emptyList(), Tuple8.projection8(emptyList<Tuple8<Int, Int, Int, Int, Int, Int, Int, String>>()).toList())
        assertEquals(emptyList(), Tuple9.projection9(emptyList<Tuple9<Int, Int, Int, Int, Int, Int, Int, Int, String>>()).toList())
    }

    @Test
    fun testTuple2ProjectionOutOfRangeInitialValidation() {
        val single = listOf(Tuple2(1, "a"))
        assertFailsWith<IllegalArgumentException> { TupleImplementor.projection(single, 2) }
        assertEquals(1, TupleImplementor.projection(single, 1).size)
    }
}
