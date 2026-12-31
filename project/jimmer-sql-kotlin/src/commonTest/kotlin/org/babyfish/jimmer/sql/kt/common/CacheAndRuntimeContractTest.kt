package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.cache.AbstractCacheFactory
import org.babyfish.jimmer.sql.cache.CacheAbandonedCallback
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.cache.FilterState
import org.babyfish.jimmer.sql.event.ChangedRef
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.SqlFunction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class TestCacheFactory : AbstractCacheFactory() {
    fun currentFilterState(): FilterState? = filterState
}

class CacheAndRuntimeContractTest {

    @Test
    fun testCacheDisableConfig() {
        val config = CacheDisableConfig()
        assertFalse(config.isDisableAll())
        assertTrue(config.getDisabledTypes().isEmpty())
        assertTrue(config.getDisabledProps().isEmpty())
        config.disableAll()
        assertTrue(config.isDisableAll())
    }

    @Test
    fun testAbstractCacheFactory() {
        val factory = TestCacheFactory()
        assertNull(factory.currentFilterState())
        val state = FilterState { true }
        factory.setFilterState(state)
        assertSame(state, factory.currentFilterState())
        val state2 = FilterState { false }
        factory.setFilterState(state2)
        assertSame(state2, factory.currentFilterState())
    }

    @Test
    fun testCacheLoader() {
        val loader = CacheLoader<String, Int> { keys -> keys.associateWith { it.length } }
        assertEquals(mapOf("a" to 1, "bbb" to 3), loader.loadAll(listOf("a", "bbb")))
        assertEquals(emptyMap(), loader.loadAll(emptyList()))
    }

    @Test
    fun testCacheAbandonedReasons() {
        assertEquals(
            listOf("CACHEABLE_FILTER_REQUIRED", "PARAMETERIZED_CACHE_REQUIRED", "FIELD_FILTER_USED"),
            CacheAbandonedCallback.Reason.values().map { it.name }
        )
        assertNotNull(CacheAbandonedCallback.Reason.valueOf("FIELD_FILTER_USED"))
    }

    @Test
    fun testChangedRef() {
        val ref = ChangedRef("old", "new")
        assertEquals("old", ref.oldValue)
        assertEquals("new", ref.newValue)
        assertEquals(ChangedRef("old", "new"), ref)
        assertEquals(ChangedRef("old", "new").hashCode(), ref.hashCode())
        assertEquals("ChangedRef{oldValue=old, newValue=new}", ref.toString())
        assertFailsWith<IllegalStateException> {
            ChangedRef<Any>(null, null).toIdRef<Any>()
        }
    }

    @Test
    fun testSqlFunctionShape() {
        val function = SqlFunction<String, Int> { value, _ -> value.length }
        assertNotNull(function)
    }
}
