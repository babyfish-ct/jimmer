package org.babyfish.jimmer.sql.ast.impl.util

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.LikePattern
import org.babyfish.jimmer.sql.ast.impl.ParameterUtils
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.compat.PlatformBiFunction
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class DataManager : AbstractDataManager<String, Int>() {
    fun put(key: String, value: Int) = putValue(key, value)
    fun putOrdered(key: String, value: Int) = putValue(key, value) { a, b -> a < b }
    fun get(key: String): Int? = getValue(key)
}

private class IdentityDataManager : AbstractIdentityDataManager<Any, Int>() {
    var created = 0
    override fun createValue(key: Any): Int {
        created++
        return created
    }
    fun get(key: Any): Int? = getValue(key)
    fun getOrCreate(key: Any): Int = getOrCreateValue(key)
    fun put(key: Any, value: Int): Boolean = putValue(key, value)
}

private class Key(val value: Int) {
    override fun equals(other: Any?): Boolean = other is Key && other.value == value
    override fun hashCode(): Int = value
}

class CommonUtilContractTest {

    @Test
    fun testArrayUtilsToObjectFromObjectArray() {
        val source = arrayOf("a", "b")
        val result = ArrayUtils.toObject(source)
        assertContentEquals<Any?>(arrayOf<Any?>("a", "b"), result)
        assertTrue(source === result)
    }

    @Test
    fun testArrayUtilsToObjectFromBooleanArray() {
        assertContentEquals(arrayOf(true, false), ArrayUtils.toObject(booleanArrayOf(true, false)))
        assertNull(ArrayUtils.toObject(null as BooleanArray?))
        assertSame(ArrayUtils.toObject(booleanArrayOf()), ArrayUtils.toObject(booleanArrayOf()))
    }

    @Test
    fun testArrayUtilsToObjectFromCharAndByteArrays() {
        assertContentEquals(arrayOf('a', 'b'), ArrayUtils.toObject(charArrayOf('a', 'b')))
        assertNull(ArrayUtils.toObject(null as CharArray?))
        assertContentEquals(arrayOf<Byte>(1, 2), ArrayUtils.toObject(byteArrayOf(1, 2)))
        assertNull(ArrayUtils.toObject(null as ByteArray?))
    }

    @Test
    fun testArrayUtilsToObjectFromNumericArrays() {
        assertContentEquals(arrayOf<Short>(2, 3), ArrayUtils.toObject(shortArrayOf(2, 3)))
        assertContentEquals(arrayOf(4, 5), ArrayUtils.toObject(intArrayOf(4, 5)))
        assertContentEquals(arrayOf(6L, 7L), ArrayUtils.toObject(longArrayOf(6L, 7L)))
        assertContentEquals(arrayOf(1.5f, 2.5f), ArrayUtils.toObject(floatArrayOf(1.5f, 2.5f)))
        assertContentEquals(arrayOf(3.5, 4.5), ArrayUtils.toObject(doubleArrayOf(3.5, 4.5)))
        assertNull(ArrayUtils.toObject(null as ShortArray?))
        assertNull(ArrayUtils.toObject(null as IntArray?))
        assertNull(ArrayUtils.toObject(null as LongArray?))
        assertNull(ArrayUtils.toObject(null as FloatArray?))
        assertNull(ArrayUtils.toObject(null as DoubleArray?))
    }

    @Test
    fun testArrayUtilsToObjectRejectsNonArray() {
        val nullValue: Any? = null
        assertFailsWith<IllegalArgumentException> { ArrayUtils.toObject(nullValue) }
        assertFailsWith<IllegalArgumentException> { ArrayUtils.toObject("abc") }
        assertFailsWith<IllegalArgumentException> { ArrayUtils.toObject(1) }
    }

    @Test
    fun testConcattedIteratorAcrossMultipleIterators() {
        val iterator = ConcattedIterator.of(
            listOf(1, 2).iterator(),
            emptyList<Int>().iterator(),
            listOf(3).iterator()
        )
        val values = mutableListOf<Int>()
        while (iterator.hasNext()) values += iterator.next()
        assertEquals(listOf(1, 2, 3), values)
        assertFalse(iterator.hasNext())
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun testConcattedIteratorWithNoIterators() {
        val iterator = ConcattedIterator.of<Int>()
        assertFalse(iterator.hasNext())
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun testConcattedIteratorWithSingleIterator() {
        val iterator = ConcattedIterator.of(listOf("a").iterator())
        assertTrue(iterator.hasNext())
        assertEquals("a", iterator.next())
        assertFalse(iterator.hasNext())
    }

    @Test
    fun testFlaternIteratorSkipsEmptyLists() {
        val iterator = FlaternIterator(listOf(listOf(1, 2), emptyList(), listOf(3)).iterator())
        val values = mutableListOf<Int>()
        while (iterator.hasNext()) values += iterator.next()
        assertEquals(listOf(1, 2, 3), values)
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun testFlaternIteratorEmptyInput() {
        val iterator = FlaternIterator(emptyList<List<Int>>().iterator())
        assertFalse(iterator.hasNext())
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun testDataManagerPutGetAndIterationOrder() {
        val manager = DataManager()
        assertTrue(manager.isEmpty())
        manager.put("a", 1)
        manager.put("b", 2)
        manager.put("a", 3)
        assertEquals(2, manager.size())
        assertEquals(3, manager.get("a"))
        assertEquals(2, manager.get("b"))
        assertNull(manager.get("missing"))
        assertEquals(listOf(2, 3), manager.toList().sorted())
        assertFalse(manager.isEmpty())
    }

    @Test
    fun testDataManagerOrderedInsertion() {
        val manager = DataManager()
        manager.putOrdered("a", 30)
        manager.putOrdered("b", 10)
        manager.putOrdered("c", 20)
        manager.putOrdered("d", 40)
        assertEquals(listOf(10, 20, 30, 40), manager.toList())
    }

    @Test
    fun testDataManagerIteratorExhaustion() {
        val manager = DataManager()
        manager.put("a", 1)
        val iterator = manager.iterator()
        assertTrue(iterator.hasNext())
        assertEquals(1, iterator.next())
        assertFalse(iterator.hasNext())
        assertFailsWith<NoSuchElementException> { iterator.next() }
    }

    @Test
    fun testIdentityDataManagerIdentitySemantics() {
        val manager = IdentityDataManager()
        val a = Key(1)
        val b = Key(1)
        val c = Key(1)
        assertEquals(1, manager.getOrCreate(a))
        assertEquals(2, manager.getOrCreate(b))
        assertEquals(1, manager.getOrCreate(a))
        assertEquals(2, manager.created)
        assertNull(manager.get(c))
        assertTrue(manager.put(c, 9))
        assertFalse(manager.put(c, 10))
        assertEquals(10, manager.get(c))
        assertEquals(1, manager.get(a))
    }

    @Test
    fun testIdentityPairSetIdentitySemantics() {
        val set = IdentityPairSet<Key, Key>()
        val a = Key(1)
        val b = Key(1)
        val c = Key(2)
        assertTrue(set.add(a, b))
        assertFalse(set.add(a, b))
        assertTrue(set.has(a, b))
        assertFalse(set.has(b, a))
        assertTrue(set.add(b, a))
        assertFalse(set.has(c, a))
    }

    @Test
    fun testInListSimpleChunking() {
        val inList = InList(listOf(1, 2, 3, 4, 5), padding = false, maximum = 2)
        val chunks = inList.map { chunk -> chunk.toList() }
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5)), chunks)
    }

    @Test
    fun testInListEmptyInput() {
        val inList = InList(emptyList<Int>(), padding = false, maximum = 3)
        assertEquals(emptyList(), inList.map { it.toList() })
    }

    @Test
    fun testInListRejectsReusedCommitter() {
        val inList = InList(listOf(1, 2, 3), padding = false, maximum = 2)
        inList.committer()
        val iterator = inList.iterator()
        iterator.next().iterator().next()
        assertFailsWith<IllegalStateException> { inList.iterator() }
    }

    @Test
    fun testLikePatternAllModesAndLeadingWildcard() {
        assertEquals("abc", LikePattern.of("abc", LikeMode.EXACT))
        assertEquals("abc%", LikePattern.of("abc", LikeMode.START))
        assertEquals("%abc", LikePattern.of("abc", LikeMode.END))
        assertEquals("%abc%", LikePattern.of("abc", LikeMode.ANYWHERE))
        assertEquals("%abc", LikePattern.of("%abc", LikeMode.END))
        assertEquals("abc%%", LikePattern.of("abc%", LikeMode.START))
    }

    @Test
    fun testParameterValidationReturnsSameNullability() {
        val value = "x"
        assertSame(value, ParameterUtils.validate("like", "pattern", value))
        val error = assertFailsWith<NullPointerException> {
            ParameterUtils.validate<Any>("between", "max", null)
        }
        assertTrue(error.message!!.contains("between"))
        assertTrue(error.message!!.contains("max"))
        assertTrue(error.message!!.contains("betweenIf"))
    }

    @Test
    fun testSqlOptionValidatorAcceptsBoundaries() {
        SqlOptionValidator.validateLocalFetchSize(null)
        SqlOptionValidator.validateLocalFetchSize(0)
        SqlOptionValidator.validateLocalFetchSize(10)
        SqlOptionValidator.validateDefaultFetchSize(null)
        SqlOptionValidator.validateDefaultFetchSize(1)
        SqlOptionValidator.validateLocalQueryTimeout(null)
        SqlOptionValidator.validateLocalQueryTimeout(0)
        SqlOptionValidator.validateDefaultQueryTimeout(null)
        SqlOptionValidator.validateDefaultQueryTimeout(1)
    }

    @Test
    fun testSqlOptionValidatorRejectsInvalidValues() {
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateLocalFetchSize(-1) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateDefaultFetchSize(0) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateLocalQueryTimeout(-1) }
        assertFailsWith<IllegalArgumentException> { SqlOptionValidator.validateDefaultQueryTimeout(0) }
    }

    @Test
    fun testExpressionPrecedenceConstants() {
        assertEquals(2, ExpressionPrecedences.TIMES)
        assertEquals(3, ExpressionPrecedences.PLUS)
        assertEquals(4, ExpressionPrecedences.COMPARISON)
        assertEquals(5, ExpressionPrecedences.NOT)
        assertEquals(6, ExpressionPrecedences.AND)
        assertEquals(7, ExpressionPrecedences.OR)
        assertTrue(ExpressionPrecedences.TIMES < ExpressionPrecedences.OR)
    }

    @Test
    fun testTupleImplementorProjection() {
        val tuples: List<TupleImplementor> = listOf(Tuple2(1, "a"), Tuple2(2, "b"))
        assertEquals(listOf(1, 2), TupleImplementor.projection(tuples, 0).toList())
        assertEquals(listOf("a", "b"), TupleImplementor.projection(tuples, 1).toList())
        assertEquals(emptyList<Any?>(), TupleImplementor.projection(emptyList(), 0).toList())
        assertFailsWith<IllegalArgumentException> { TupleImplementor.projection(tuples, -1) }
        assertFailsWith<IllegalArgumentException> { TupleImplementor.projection(tuples, 2) }
    }

    @Test
    fun testTupleImplementorCopyToAndConvert() {
        val tuple = Tuple3("a", "b", "c")
        assertEquals(3, tuple.size())
        assertEquals("b", tuple[1])
        val target = arrayOfNulls<Any?>(5)
        val copied = tuple.copyTo(target, 1)
        assertEquals(3, copied)
        assertEquals(listOf(null, "a", "b", "c", null), target.toList())
        val converted = tuple.convert(PlatformBiFunction { value, index ->
            if (index == 1) "x" else value
        })
        assertEquals(listOf("a", "x", "c"), listOf(converted[0], converted[1], converted[2]))
    }

    @Test
    fun testTupleImplementorLongTupleConversion() {
        val tuple = Tuple9(1, 2, 3, 4, 5, 6, 7, 8, 9)
        val converted = tuple.convert(PlatformBiFunction { value, index -> (value as Int) + index })
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15, 17), (0 until 9).map { converted[it] })
        val tuple4 = Tuple4(1, 2, 3, 4)
        assertEquals(4, tuple4.size())
        assertEquals(3, tuple4[2])
    }
}
