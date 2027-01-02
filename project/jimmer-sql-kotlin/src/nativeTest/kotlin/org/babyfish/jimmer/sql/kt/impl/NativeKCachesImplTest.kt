package org.babyfish.jimmer.sql.kt.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.runtime.SqlConnection

private class CacheModel
private class Holder(val cacheKey: Int)

private class DummyCache(
    private val immutableType: ImmutableType,
    private val immutableProp: ImmutableProp? = null
) : Cache<String, Int> {
    override fun type(): ImmutableType = immutableType
    override fun prop(): ImmutableProp? = immutableProp
    override fun getAll(keys: Collection<String>, env: CacheEnvironment<String, Int>): Map<String, Int> = emptyMap()
    override fun deleteAll(keys: Collection<String>, reason: Any?) {}
}

private class DummyEvent : DatabaseEvent {
    override fun isChanged(prop: ImmutableProp): Boolean = false
    override fun isChanged(prop: TypedProp<*, *>): Boolean = false
    override val connection: SqlConnection? = null
    override val reason: Any? = "event"
    override val isEvict: Boolean = false
}

class NativeKCachesImplTest {

    @Test
    fun testNativeKCachesFacade() {
        val type = ImmutableType.newBuilder("1", CacheModel::class)
            .id(0, "cacheKey", Int::class)
            .build()
        val prop = type.idProp
        val objectCache = DummyCache(type)
        val propertyCache = DummyCache(type, prop)
        val event = DummyEvent()
        var lastObjectType: ImmutableType? = null
        var lastProp: ImmutableProp? = null
        val caches = object : Caches {
            override val abandonedCallback = null
            override fun <K, V> getObjectCache(type: ImmutableType): Cache<K, V>? {
                lastObjectType = type
                @Suppress("UNCHECKED_CAST")
                return objectCache as Cache<K, V>
            }
            override fun <K, V> getPropertyCache(prop: ImmutableProp): Cache<K, V>? {
                lastProp = prop
                @Suppress("UNCHECKED_CAST")
                return propertyCache as Cache<K, V>
            }
            override fun isAffectedBy(e: DatabaseEvent): Boolean = e === event
        }
        val kCaches = KCachesImpl(caches)
        assertTrue(objectCache === kCaches.getObjectCache<Any, CacheModel>(CacheModel::class))
        val registered = ImmutableType.get(CacheModel::class)
        assertTrue(objectCache === kCaches.getObjectCache<Any, Any>(registered))
        assertEquals(registered, lastObjectType)
        assertTrue(propertyCache === kCaches.getPropertyCache<Any, Any>(prop))
        assertEquals(prop, lastProp)
        assertTrue(propertyCache === kCaches.getPropertyCache<Any, Any>(Holder::cacheKey))
        assertEquals("cacheKey", lastProp!!.name)
        assertEquals(true, kCaches.isAffectedBy(event))
        assertEquals(false, kCaches.isAffectedBy(DummyEvent()))
    }
}
