package org.babyfish.jimmer.impl.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.babyfish.jimmer.compat.PlatformSupplier
import org.babyfish.jimmer.lang.Lazy

class CoreUtilsTest {

    @Test
    fun testLazyEvaluatesOnce() {
        var calls = 0
        val lazy = Lazy(PlatformSupplier {
            calls++
            "value-$calls"
        })
        assertEquals(0, calls)
        assertEquals("value-1", lazy.get())
        assertEquals("value-1", lazy.get())
        assertEquals(1, calls)
    }

    @Test
    fun testCollectionUtils() {
        assertEquals(listOf("a", "b"), CollectionUtils.toListOrNull(arrayOf("a", "b")))
        assertNull(CollectionUtils.toListOrNull<String>(null))
        assertEquals(1, CollectionUtils.first(listOf(1, 2)))
        assertEquals(2, CollectionUtils.first(setOf(2, 3)))
        val result = CollectionUtils.map(listOf("a", null, "bb")) { it!!.length }
        assertEquals(listOf(1, 2), result)
    }

    @Test
    fun testKeywords() {
        assertTrue(Keywords.ILLEGAL_PROP_NAMES.contains("hashCode"))
        assertTrue(Keywords.ILLEGAL_PROP_NAMES.contains("__isLoaded"))
        assertTrue(Keywords.ILLEGAL_PROP_NAMES.contains("asTableEx"))
        assertEquals(false, Keywords.ILLEGAL_PROP_NAMES.contains("ordinaryProperty"))
    }

    @Test
    fun testObjectUtil() {
        var calls = 0
        val first = ObjectUtil.optionalFirstNonNullOf<String?>(
            PlatformSupplier { calls++; null },
            PlatformSupplier { calls++; "value" },
            PlatformSupplier { calls++; "later" }
        )
        assertEquals("value", first)
        assertEquals(2, calls)
        assertNull(ObjectUtil.optionalFirstNonNullOf<String?>(PlatformSupplier<String?> { null }))
        assertEquals("x", ObjectUtil.firstNonNullOf<String?>(PlatformSupplier<String?> { null }, PlatformSupplier { "x" }))
        val error = assertFailsWith<IllegalStateException> {
            ObjectUtil.firstNonNullOf<String?>(PlatformSupplier<String?> { null })
        }
        assertTrue(error.message!!.contains("supplies non null value"))
    }
}

class DependencyTest {
    @Test
    fun testEmptyDependencyEqualityAndString() {
        val a = org.babyfish.jimmer.meta.Dependency()
        val b = org.babyfish.jimmer.meta.Dependency()
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertEquals("Dependency{props=[]}", a.toString())
    }
}
