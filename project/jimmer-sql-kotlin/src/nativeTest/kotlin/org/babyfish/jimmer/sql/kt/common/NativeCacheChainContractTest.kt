package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheAbandonedCallback
import org.babyfish.jimmer.sql.cache.CacheConfig
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.cache.CacheFactory
import org.babyfish.jimmer.sql.cache.UsedCache
import org.babyfish.jimmer.sql.cache.CachesImpl
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.cache.ParameterMaps
import org.babyfish.jimmer.sql.cache.chain.ChainCacheBuilder
import org.babyfish.jimmer.sql.cache.chain.SimpleBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractBinder
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.loader.TransientResolverContext
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.AssociationListener
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.event.EntityListener
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertSame
import kotlin.test.assertNotNull
import kotlin.test.assertFalse

private object NativeFakeClient : SqlClient
private object NativeFakeConnection : SqlConnection by NativeTestDbConnection()

private class RecordingSimpleBinder(
    val values: MutableMap<String, String>
) : SimpleBinder<String, String> {

    val deletedKeys = mutableSetOf<String>()
    var setAllCount = 0

    override fun type(): ImmutableType? = null
    override fun prop(): ImmutableProp? = null

    override fun getAll(keys: Collection<String>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (key in keys) {
            val value = values[key]
            if (value != null) result[key] = value
        }
        return result
    }

    override fun setAll(map: Map<String, String>) {
        setAllCount++
        values.putAll(map)
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deletedKeys.addAll(keys)
        for (key in keys) values.remove(key)
    }
}

private class RecordingParameterizedBinder : SimpleBinder.Parameterized<String, String> {

    val deletedKeys = mutableSetOf<String>()
    var lastParameterMap: PlatformSortedMap<String, Any>? = null

    override fun type(): ImmutableType? = null
    override fun prop(): ImmutableProp? = null

    override fun getAll(
        keys: Collection<String>,
        parameterMap: PlatformSortedMap<String, Any>
    ): Map<String, String> {
        lastParameterMap = parameterMap
        return keys.associateWith { "${parameterMap["tenant"]}:$it" }
    }

    override fun setAll(
        map: Map<String, String>,
        parameterMap: PlatformSortedMap<String, Any>
    ) {
        lastParameterMap = parameterMap
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deletedKeys.addAll(keys)
    }
}

class NativeCacheChainContractTest {

    @Test
    fun testChainCacheLoaderAndBinder() {
        val binder = RecordingSimpleBinder(mutableMapOf("a" to "cached:a"))
        val chain = ChainCacheBuilder<String, String>()
            .add(binder)
            .build()
        assertNotNull(chain)
        val loader = CacheLoader<String, String> { keys ->
            keys.associateWith { "loaded:$it" }
        }
        val env = CacheEnvironment<String, String>(
            NativeFakeClient,
            NativeFakeConnection,
            loader,
            false
        )
        assertEquals(
            mapOf("a" to "cached:a", "b" to "loaded:b"),
            chain.getAll(listOf("a", "b"), env)
        )
        assertEquals("loaded:b", binder.values["b"])
        assertEquals(1, binder.setAllCount)
        chain.deleteAll(listOf("a"), "reason")
        assertEquals(setOf("a"), binder.deletedKeys)
        assertTrue("a" !in binder.values)
    }

    @Test
    fun testParameterizedChainCache() {
        val binder = RecordingParameterizedBinder()
        val chain = ChainCacheBuilder<String, String>()
            .add(binder)
            .build()
        assertTrue(chain is Cache.Parameterized<*, *>)
        val loader = CacheLoader<String, String> { keys ->
            keys.associateWith { "loaded:$it" }
        }
        val env = CacheEnvironment<String, String>(
            NativeFakeClient,
            NativeFakeConnection,
            loader,
            false
        )
        @Suppress("UNCHECKED_CAST")
        val parameterized = chain as Cache.Parameterized<String, String>
        val parameterMap = ParameterMaps.of<String, Any>("tenant", "T")
        assertEquals(
            mapOf("a" to "T:a", "b" to "T:b"),
            parameterized.getAll(listOf("a", "b"), parameterMap, env)
        )
        assertEquals("T", binder.lastParameterMap?.get("tenant"))
        parameterized.deleteAll(listOf("a"), "reason")
        assertEquals(setOf("a"), binder.deletedKeys)
    }

    @Test
    fun testChainCacheBuilderValidation() {
        assertNull(ChainCacheBuilder<String, String>().build())
        val builder = ChainCacheBuilder<String, String>()
            .add(RecordingSimpleBinder(mutableMapOf()))
        assertFailsWith<IllegalStateException> {
            builder.add(RecordingParameterizedBinder())
        }
    }
}

private class CacheTestType

private class FakeTriggers : Triggers {
    val entityListeners = mutableListOf<EntityListener<*>>()
    val associationListeners = mutableListOf<AssociationListener>()
    override fun addEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        entityListeners += listener
    }
    override fun removeEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        entityListeners -= listener
    }
    override fun addEntityListener(listener: EntityListener<*>) { entityListeners += listener }
    override fun removeEntityListener(listener: EntityListener<*>) { entityListeners -= listener }
    override fun addAssociationListener(prop: org.babyfish.jimmer.meta.ImmutableProp?, listener: AssociationListener) {
        associationListeners += listener
    }
    override fun removeAssociationListener(prop: org.babyfish.jimmer.meta.ImmutableProp?, listener: AssociationListener) {
        associationListeners -= listener
    }
    override fun addAssociationListener(listener: AssociationListener) { associationListeners += listener }
    override fun removeAssociationListener(listener: AssociationListener) { associationListeners -= listener }
    override fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: org.babyfish.jimmer.sql.runtime.SqlConnection?, reason: Any?) {}
    override fun fireMiddleTableDelete(prop: org.babyfish.jimmer.meta.ImmutableProp, sourceId: Any?, targetId: Any?, con: org.babyfish.jimmer.sql.runtime.SqlConnection?, reason: Any?) {}
    override fun fireMiddleTableInsert(prop: org.babyfish.jimmer.meta.ImmutableProp, sourceId: Any?, targetId: Any?, con: org.babyfish.jimmer.sql.runtime.SqlConnection?, reason: Any?) {}
    override fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: org.babyfish.jimmer.sql.runtime.SqlConnection?, reason: Any?) {}
    override fun fireAssociationEvict(prop: org.babyfish.jimmer.meta.ImmutableProp, sourceId: Any?, con: org.babyfish.jimmer.sql.runtime.SqlConnection?, reason: Any?) {}
    override val isTransaction: Boolean = false
}

private class FakeDatabaseEvent(
    override val connection: org.babyfish.jimmer.sql.runtime.SqlConnection?
) : DatabaseEvent {
    override fun isChanged(prop: org.babyfish.jimmer.meta.ImmutableProp): Boolean = false
    override fun isChanged(prop: org.babyfish.jimmer.meta.TypedProp<*, *>): Boolean = false
    override val reason: Any? = null
    override val isEvict: Boolean = true
}

class NativeCacheRuntimeContractTest {

    @Test
    fun testCachesImplAndDisableConfig() {
        val triggers = FakeTriggers()
        val caches = CachesImpl(
            triggers,
            emptyMap<ImmutableType, Cache<*, *>?>(),
            emptyMap<org.babyfish.jimmer.meta.ImmutableProp, Cache<*, *>?>(),
            null,
            null
        )
        assertTrue(CachesImpl.isEmpty(caches))
        assertTrue(caches.objectCacheMap.isEmpty())
        assertTrue(caches.propCacheMap.isEmpty())
        val type = ImmutableType.newBuilder("1", CacheTestType::class)
            .id(0, "id", Long::class)
            .build()
        assertNull(caches.getObjectCache<String, String>(type))
        assertNull(caches.abandonedCallback)
        assertTrue(caches.isAffectedBy(FakeDatabaseEvent(null)))
        CachesImpl.initialize(caches, object : SqlClient {})
    }
}

private class CacheConfigEntity
private class SimpleCache(
    private val cacheType: ImmutableType
) : Cache<String, String> {
    override fun type(): ImmutableType = cacheType
    override fun prop(): ImmutableProp? = null
    override fun getAll(
        keys: Collection<String>,
        env: CacheEnvironment<String, String>
    ): Map<String, String> = emptyMap()
    override fun deleteAll(keys: Collection<String>, reason: Any?) {}
}

class NativeCacheConfigContractTest {

    @Test
    fun testCacheConfigBuildAndValidation() {
        val type = ImmutableType.newBuilder("1", CacheConfigEntity::class)
            .id(0, "id", Long::class)
            .build()
        val jType = platformClassOf(CacheConfigEntity::class)
        val config = CacheConfig()
            .setCacheFactory(object : CacheFactory {
                override fun createObjectCache(type: ImmutableType): Cache<*, *> =
                    SimpleCache(type)
            })
        val caches = config.build(
            "ms",
            { listOf(type) },
            FakeTriggers(),
            { it.toSet() },
            object : JsonCodec {}
        ) as CachesImpl
        assertNotNull(caches)
        assertFalse(CachesImpl.isEmpty(caches))
        val cache = caches.getObjectCache<String, String>(type)
        assertNotNull(cache)
        assertTrue(cache is UsedCache<*, *>)
        assertEquals(emptyMap(), cache.getAll(listOf("a"), CacheEnvironment(
            object : SqlClient {},
            NativeFakeConnection,
            CacheLoader { emptyMap() },
            false
        )))

        val explicit = CacheConfig().setObjectCache(jType, null)
        val empty = explicit.build(
            null,
            { listOf(type) },
            FakeTriggers(),
            { it.toSet() },
            object : JsonCodec {}
        )
        assertTrue(CachesImpl.isEmpty(empty))
        assertFailsWith<IllegalArgumentException> {
            CacheConfig().setAssociatedIdCache(
                org.babyfish.jimmer.sql.compat.platformClassOf(CacheConfigEntity::class)
                    .let { _ -> ImmutableType.get(CacheConfigEntity::class).idProp }
                ,
                null
            )
        }
    }
}



private class TransientResolverTestEntity
private class BinderBaseTestEntity

private class TestBinder(type: ImmutableType?) : AbstractBinder<String>(type, null) {
    val deleted = mutableListOf<Collection<String>>()
    override fun deleteAllImpl(keys: Collection<String>) { deleted += keys }
    override fun matched(reason: Any?): Boolean = reason == "yes"
}

private object FakeTransientConnection : SqlConnection by NativeTestDbConnection()

class NativeTransientResolverContractTest {

    @Test
    fun testContextAndCurrentConnection() {
        val prop = ImmutableType.newBuilder("1", TransientResolverTestEntity::class)
            .id(0, "id", Long::class)
            .build()
            .idProp
        val resolver = object : TransientResolver<String, String> {
            override fun resolve(ids: Collection<String>): Map<String, String> = ids.associateWith { it }
        }
        assertNull(TransientResolverContext.peek())
        val outer = TransientResolverContext.push(FakeTransientConnection, prop, resolver, listOf("a"))
        assertSame(outer, TransientResolverContext.peek())
        assertSame(FakeTransientConnection, TransientResolver.currentConnection())
        assertEquals(setOf("a"), outer.sourceIds)
        assertSame(prop, outer.prop)
        assertSame(resolver, outer.resolver)
        assertFailsWith<IllegalStateException> {
            TransientResolverContext.push(FakeTransientConnection, prop, resolver, listOf("a"))
        }
        TransientResolverContext.pop(outer)
        assertNull(TransientResolverContext.peek())
    }
}

class NativeBinderBaseContractTest {

    @Test
    fun testAbstractBinder() {
        val type = ImmutableType.newBuilder("1", BinderBaseTestEntity::class)
            .id(0, "id", Long::class)
            .build()
        val binder = TestBinder(type)
        assertSame(type, binder.type())
        assertNull(binder.prop())
        binder.deleteAll(listOf("a"), "no")
        assertTrue(binder.deleted.isEmpty())
        binder.deleteAll(listOf("a"), "yes")
        binder.deleteAll(listOf("b"), null)
        assertEquals(listOf<Collection<String>>(listOf("a"), listOf("b")), binder.deleted)
        assertTrue(binder.toString().startsWith("Test("))
        assertFailsWith<IllegalArgumentException> { TestBinder(null as ImmutableType?) }
    }
}
