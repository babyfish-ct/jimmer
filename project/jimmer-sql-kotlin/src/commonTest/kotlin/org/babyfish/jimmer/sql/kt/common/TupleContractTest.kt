package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.ast.tuple.map
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TupleContractTest {

    @Test
    fun testTuple2() {
        val tuple = Tuple2("a", 1)
        assertEquals("a", tuple._1)
        assertEquals(1, tuple._2)
        assertEquals(2, tuple.size())
        assertEquals("a", tuple[0])
        assertEquals(1, tuple[1])
        assertFailsWith<IllegalArgumentException> { tuple[2] }

        val converted = tuple.convert { value, index ->
            if (index == 0) value.toString().uppercase() else (value as Int) + 1
        } as Tuple2<*, *>
        assertEquals("A", converted._1)
        assertEquals(2, converted._2)

        val tuples = listOf(Tuple2("a", 1), Tuple2("b", 2), Tuple2("c", 3))
        assertEquals(mapOf("a" to 1, "b" to 2, "c" to 3), Tuple2.toMap(tuples))
        assertEquals(
            mapOf("a" to listOf(1), "b" to listOf(2), "c" to listOf(3)),
            Tuple2.toMultiMap(tuples)
        )
        assertEquals(listOf("a", "b", "c"), Tuple2.projection1(tuples).toList())
        assertEquals(listOf(1, 2, 3), Tuple2.projection2(tuples).toList())
        assertEquals("a:1", tuple.map { a, b -> "$a:$b" })
    }

    @Test
    fun testTuple3AndTuple9() {
        val tuple3 = Tuple3("a", 1, true)
        assertEquals(3, tuple3.size())
        assertEquals("a", tuple3._1)
        assertEquals(1, tuple3._2)
        assertEquals(true, tuple3._3)
        assertEquals("a", tuple3[0])
        assertEquals(1, tuple3[1])
        assertEquals(true, tuple3[2])
        assertFailsWith<IllegalArgumentException> { tuple3[3] }
        val triples = listOf(Tuple3("a", 1, true), Tuple3("b", 2, false))
        assertEquals(listOf("a", "b"), Tuple3.projection1(triples).toList())
        assertEquals(listOf(1, 2), Tuple3.projection2(triples).toList())
        assertEquals(listOf(true, false), Tuple3.projection3(triples).toList())
        assertEquals("a/1/true", tuple3.map { a, b, c -> "$a/$b/$c" })

        val tuple9 = Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9)
        assertEquals(9, tuple9.size())
        assertEquals(1, tuple9._1)
        assertEquals(9, tuple9._9)
        for (i in 0 until 9) {
            assertEquals(i + 1, tuple9[i])
        }
        assertEquals(45, tuple9.map { a, b, c, d, e, f, g, h, i -> a + b + c + d + e + f + g + h + i })
        assertTrue(Tuple9.projection1(listOf(tuple9)).toList() == listOf(1))
    }
}
