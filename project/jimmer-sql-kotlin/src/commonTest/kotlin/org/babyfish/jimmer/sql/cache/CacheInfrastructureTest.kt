package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.AssociationListener
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.event.EntityListener
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.by
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookStore
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun bookEntity(): CommonSqlBook = new(CommonSqlBook::class).by {
    bookId = 1L
    bookName = "book"
    bookEdition = 1
    bookState = CommonSqlBookState.ACTIVE
}

private fun storeEntity(): CommonSqlBookStore = new(CommonSqlBookStore::class).by {
    storeId = 2L
    storeName = "store"
}

private fun bookType(): ImmutableType = (bookEntity() as ImmutableSpi).__type()

private fun storeType(): ImmutableType = (storeEntity() as ImmutableSpi).__type()

private fun bookProp(name: String): ImmutableProp = bookType().getProp(name)

private open class RecordingCache<K, V>(
    private val cacheType: ImmutableType,
    private val cacheProp: ImmutableProp? = null,
    private val values: MutableMap<K, V> = linkedMapOf()
) : Cache<K, V> {

    val deletedKeys = mutableListOf<Collection<K>>()
    val deleteReasons = mutableListOf<Any?>()
    val loadedKeys = mutableListOf<Collection<K>>()
    var returnValueMap: Map<K, V>? = null

    override fun type(): ImmutableType = cacheType

    override fun prop(): ImmutableProp? = cacheProp

    override fun getAll(keys: Collection<K>, env: CacheEnvironment<K, V>): Map<K, V> {
        loadedKeys += keys.toList()
        return returnValueMap ?: keys.mapNotNull { key -> values[key]?.let { key to it } }.toMap()
    }

    override fun deleteAll(keys: Collection<K>, reason: Any?) {
        deletedKeys += keys.toList()
        deleteReasons += reason
        keys.forEach { values.remove(it) }
    }

    fun put(key: K, value: V) {
        values[key] = value
    }
}

private class ParameterizedRecordingCache<K, V>(
    cacheType: ImmutableType,
    cacheProp: ImmutableProp?,
    val parameterValues: MutableMap<String, MutableMap<K, V>> = linkedMapOf()
) : RecordingCache<K, V>(cacheType, cacheProp), Cache.Parameterized<K, V> {
    val parameterLoaded = mutableListOf<Pair<Collection<K>, Map<String, Any>>>()

    override fun getAll(
        keys: Collection<K>,
        parameterMap: org.babyfish.jimmer.sql.compat.PlatformSortedMap<String, Any>,
        env: CacheEnvironment<K, V>
    ): Map<K, V> {
        parameterLoaded += keys.toList() to parameterMap.toMap()
        val map = parameterValues[parameterMap["tenant"]?.toString()] ?: emptyMap()
        return keys.mapNotNull { key -> map[key]?.let { key to it } }.toMap()
    }
}

private class ExposedUsedCache(
    cache: Cache<Any, Any?>,
    operator: CacheOperator?
) : UsedCacheImpl<Any, Any?>(cache, operator) {
    fun validate(value: Any?) = validateResult(value)
    fun loadingBlock(block: () -> Any?): Any? = loading { block() }
}

private class ExposedParameterizedUsedCache(
    cache: Cache.Parameterized<Any, Any?>,
    operator: CacheOperator?
) : UsedCacheImpl<Any, Any?>(cache, operator) {
    fun validate(value: Any?) = validateResult(value)
}

private class TestTriggers(
    override val isTransaction: Boolean = false
) : Triggers {

    val entityListeners = mutableListOf<Pair<ImmutableType?, EntityListener<*>>>()
    val associationListeners = mutableListOf<Pair<ImmutableProp?, AssociationListener>>()

    @Suppress("UNCHECKED_CAST")
    override fun addEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        entityListeners += immutableType to listener
    }

    override fun removeEntityListener(immutableType: ImmutableType?, listener: EntityListener<*>) {
        entityListeners.removeAll { it.first === immutableType && it.second === listener }
    }

    @Suppress("UNCHECKED_CAST")
    override fun addEntityListener(listener: EntityListener<*>) {
        entityListeners += null to listener
    }

    override fun removeEntityListener(listener: EntityListener<*>) {
        entityListeners.removeAll { it.first == null && it.second === listener }
    }

    override fun addAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        associationListeners += prop to listener
    }

    override fun removeAssociationListener(prop: ImmutableProp?, listener: AssociationListener) {
        associationListeners.removeAll { it.first === prop && it.second === listener }
    }

    override fun addAssociationListener(listener: AssociationListener) {
        associationListeners += null to listener
    }

    override fun removeAssociationListener(listener: AssociationListener) {
        associationListeners.removeAll { it.first == null && it.second === listener }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fireEntity(event: EntityEvent<*>) {
        for ((type, listener) in entityListeners.toList()) {
            if (type == null || type === event.immutableType || type.isAssignableFrom(event.immutableType)) {
                @Suppress("UNCHECKED_CAST")
                (listener as EntityListener<Any?>).onChange(event as EntityEvent<Any?>)
            }
        }
    }

    private fun fireAssociation(event: AssociationEvent) {
        for ((prop, listener) in associationListeners.toList()) {
            if (prop == null || prop === event.immutableProp) {
                listener.onChange(event)
            }
        }
    }

    override fun fireEntityTableChange(oldRow: Any?, newRow: Any?, con: SqlConnection?, reason: Any?) {
        fireEntity(EntityEvent<Any?>(oldRow, newRow, con, reason))
    }

    override fun fireMiddleTableDelete(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        fireAssociation(AssociationEvent(prop, sourceId, targetId, null, con, reason))
    }

    override fun fireMiddleTableInsert(
        prop: ImmutableProp,
        sourceId: Any?,
        targetId: Any?,
        con: SqlConnection?,
        reason: Any?
    ) {
        fireAssociation(AssociationEvent(prop, sourceId, null, targetId, con, reason))
    }

    override fun fireEntityEvict(type: ImmutableType, sourceId: Any?, con: SqlConnection?, reason: Any?) {
        fireEntity(EntityEvent.evict<Any?>(type, sourceId, con, reason))
    }

    override fun fireAssociationEvict(prop: ImmutableProp, sourceId: Any?, con: SqlConnection?, reason: Any?) {
        fireAssociation(AssociationEvent(prop, sourceId, con, reason))
    }
}

private class TestDatabaseEvent(
    override val connection: SqlConnection?,
    override val reason: Any? = null
) : DatabaseEvent {
    override fun isChanged(prop: ImmutableProp): Boolean = false
    override fun isChanged(prop: TypedProp<*, *>): Boolean = false
    override val isEvict: Boolean = true
}

private class TestTracker : org.babyfish.jimmer.sql.cache.spi.AbstractCacheTracker() {
    val published = mutableListOf<CacheTracker.InvalidateEvent>()
    override fun publishInvalidationEvent(event: CacheTracker.InvalidateEvent) {
        published += event
    }
}

private class TestOperator(
    var suspendOnDelete: Boolean = false
) : CacheOperator {
    val deleted = mutableListOf<Triple<Any?, Any?, Any?>>()
    val deletedAll = mutableListOf<Triple<Collection<Any?>, Any?, Any?>>()

    override fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?) {
        deleted += Triple(cache, key, reason)
    }

    override fun deleteAll(cache: UsedCache<Any, *>, keys: Collection<Any?>, reason: Any?) {
        deletedAll += Triple(keys, cache, reason)
    }
}

class CacheInfrastructureTest {

    @Test
    fun testCacheDisableConfigDisableAll() {
        val config = CacheDisableConfig()
        assertFalse(config.isDisableAll())
        assertTrue(config.getDisabledTypes().isEmpty())
        assertTrue(config.getDisabledProps().isEmpty())
        config.disableAll()
        assertTrue(config.isDisableAll())
    }

    @Test
    fun testCacheDisableConfigDisableByTypeClassAndMetadata() {
        val config = CacheDisableConfig()
        config.disable(platformClassOf(CommonSqlBook::class))
        assertEquals(setOf(bookType()), config.getDisabledTypes())
        config.disable(storeType())
        assertEquals(setOf(bookType(), storeType()), config.getDisabledTypes())
        assertTrue(config.getDisabledProps().isEmpty())
    }

    @Test
    fun testCacheDisableConfigDisableByTypedAndRawProp() {
        val typed = TypedProp.scalar<CommonSqlBook, String>(bookProp("bookName"))
        val config = CacheDisableConfig()
        config.disable(typed)
        assertEquals(setOf(bookProp("bookName")), config.getDisabledProps())
        config.disable(bookProp("bookEdition"))
        assertEquals(setOf(bookProp("bookName"), bookProp("bookEdition")), config.getDisabledProps())
    }

    @Test
    fun testCompositeCacheAbandonedCallbackInvokesAllInOrder() {
        val calls = mutableListOf<String>()
        val c1 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
                calls += "c1:${prop.name}:${reason.name}"
            }
        }
        val c2 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {
                calls += "c2:${prop.name}:${reason.name}"
            }
        }
        CompositeCacheAbandonedCallback(listOf(c1, c2)).abandoned(
            bookProp("store"),
            CacheAbandonedCallback.Reason.FIELD_FILTER_USED
        )
        assertEquals(listOf("c1:store:FIELD_FILTER_USED", "c2:store:FIELD_FILTER_USED"), calls)
    }

    @Test
    fun testCompositeCacheAbandonedCallbackEqualityAndHashCode() {
        val c1 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        val c2 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        val a = CompositeCacheAbandonedCallback(listOf(c1, c2))
        val b = CompositeCacheAbandonedCallback(listOf(c1, c2))
        val c = CompositeCacheAbandonedCallback(listOf(c2, c1))
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertSame(a, a)
        assertNotEquals<Any>(a, "x")
    }

    @Test
    fun testCompositeCacheAbandonedCallbackCombine() {
        val c1 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        val c2 = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        assertNull(CompositeCacheAbandonedCallback.combine(emptyList()))
        assertNull(CompositeCacheAbandonedCallback.combine(listOf(null, null)))
        assertSame(c1, CompositeCacheAbandonedCallback.combine(listOf(null, c1, c1)))
        val combined = CompositeCacheAbandonedCallback.combine(listOf(c1, c2))!!
        assertTrue(combined is CompositeCacheAbandonedCallback)
        assertEquals(combined, CompositeCacheAbandonedCallback.combine(listOf(c1, c2))!!)
        assertEquals(combined.hashCode(), CompositeCacheAbandonedCallback.combine(listOf(c1, c2))!!.hashCode())
    }

    @Test
    fun testCacheLoaderDefaultMethods() {
        val loader = CacheLoader<String, Int> { keys -> keys.associateWith { it.length } }
        assertEquals(mapOf("a" to 1, "abc" to 3), loader.loadAll(listOf("a", "abc")))
        assertEquals(emptyMap(), loader.loadAll(emptyList()))
    }

    @Test
    fun testCacheLoaderWrapperHandlesEmptyKeys() {
        var called = false
        val loader = CacheLoaderWrapper<String, String>(
            { keys -> called = true; keys.associateWith { it } },
            requiresNewDraftContext = false
        )
        assertEquals(emptyMap(), loader.loadAll(emptyList()))
        assertFalse(called)
        assertEquals(mapOf("a" to "a"), loader.loadAll(listOf("a")))
        assertTrue(called)
    }

    @Test
    fun testCacheLoaderWrapperWrapsOnce() {
        val loader = CacheLoader<String, String> { keys -> keys.associateWith { it } }
        val wrapped = CacheLoaderWrapper.wrap(loader, true)
        assertSame(wrapped, CacheLoaderWrapper.wrap(wrapped, false))
        assertTrue(wrapped is CacheLoaderWrapper)
    }

    @Test
    fun testCacheLoaderWrapperResolvesDraftsWhenRequired() {
        val loader = CacheLoader<String, Any> { keys -> keys.associateWith { bookEntity() } }
        val wrapped = CacheLoaderWrapper.wrap(loader, false)
        assertEquals(listOf("a"), wrapped!!.loadAll(listOf("a")).keys.toList())
    }

    @Test
    fun testUsedCacheWrapAndUnwrap() {
        val raw = RecordingCache<Long, String>(bookType())
        val wrapped = UsedCacheImpl.wrap(raw, null)!!
        assertSame(wrapped, UsedCacheImpl.wrap(wrapped, null))
        assertSame(raw, UsedCacheImpl.unwrap(wrapped))
        assertNull(UsedCacheImpl.wrap<Long, String>(null, null))
        assertNull(UsedCacheImpl.unwrap<Long, String>(null))
        assertSame(raw, UsedCacheImpl.unwrap(raw))
    }

    @Test
    fun testUsedCacheWrapChangesOperator() {
        val raw = RecordingCache<Long, String>(bookType())
        val op1 = TestOperator()
        val op2 = TestOperator()
        val wrapped1 = UsedCacheImpl.wrap(raw, op1)!!
        val wrapped2 = UsedCacheImpl.wrap(wrapped1, op2)!!
        assertSame(raw, UsedCacheImpl.unwrap(wrapped2))
        wrapped2.delete(9L, "r")
        assertEquals(1, op2.deleted.size)
        assertTrue(op1.deleted.isEmpty())
    }

    @Test
    fun testUsedCacheWrapParameterized() {
        val raw = ParameterizedRecordingCache<Long, String>(bookType(), null)
        val wrapped = UsedCacheImpl.wrap(raw, null)
        assertTrue(wrapped is ParameterizedUsedCacheImpl<*, *>)
        assertSame(raw, UsedCacheImpl.unwrap(wrapped!!))
    }

    @Test
    fun testUsedCacheEqualsHashCodeAndToString() {
        val raw = RecordingCache<Long, String>(bookType())
        val a = UsedCacheImpl.wrap(raw, null)!!
        val b = UsedCacheImpl.wrap(raw, null)!!
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertSame(a, a)
        assertNotEquals(a, UsedCacheImpl.wrap(RecordingCache<Long, String>(bookType()), null))
        assertTrue(a.toString().contains("CacheWrapper"))
    }

    @Test
    fun testUsedCacheDeleteMethodsDelegateToRawWithoutOperator() {
        val raw = RecordingCache<Long, String>(bookType())
        var reasons = mutableListOf<Any?>()
        val cache = UsedCacheImpl.wrap(raw, null)!!
        raw.put(1L, "a")
        raw.put(2L, "b")
        cache.delete(1L)
        cache.delete(2L, "why")
        assertEquals(2, raw.deletedKeys.size)
        assertEquals(listOf(1L), raw.deletedKeys[0])
        assertEquals(listOf(2L), raw.deletedKeys[1])
        assertEquals(listOf<Any?>(null, "why"), raw.deleteReasons)
    }

    @Test
    fun testUsedCacheDeleteAllDelegatesToOperatorWhenPresent() {
        val raw = RecordingCache<Long, String>(bookType())
        val operator = TestOperator()
        val cache = UsedCacheImpl.wrap(raw, operator)!!
        cache.delete(1L, "r1")
        cache.deleteAll(listOf(2L, 3L))
        cache.deleteAll(listOf(4L, 5L), "r2")
        assertEquals(1, operator.deleted.size)
        assertEquals(1L, operator.deleted[0].second)
        assertEquals("r1", operator.deleted[0].third)
        assertEquals(2, operator.deletedAll.size)
        assertEquals(listOf<Any?>(2L, 3L), operator.deletedAll[0].first)
        assertEquals(listOf<Any?>(4L, 5L), operator.deletedAll[1].first)
        assertEquals("r2", operator.deletedAll[1].third)
    }

    @Test
    fun testUsedCacheDeleteAllEmptyAndSingleOptimization() {
        val raw = RecordingCache<Long, String>(bookType())
        val operator = TestOperator()
        val cache = UsedCacheImpl.wrap(raw, operator)!!
        cache.deleteAll(emptyList())
        cache.deleteAll(listOf(1L))
        assertTrue(operator.deletedAll.isEmpty())
        assertEquals(1, operator.deleted.size)
        assertEquals(1L, operator.deleted[0].second)
    }

    @Test
    fun testUsedCacheValidationObjectCache() {
        val raw = RecordingCache<Any, Any>(bookType())
        val cache = ExposedUsedCache(raw as Cache<Any, Any?>, null)
        cache.validate(bookEntity())
        assertFailsWith<IllegalArgumentException> { cache.validate("simple") }
        assertFailsWith<IllegalArgumentException> { cache.validate(listOf(bookEntity())) }
        assertFailsWith<IllegalArgumentException> { cache.validate(object : Any(), Draft {}) }
    }

    @Test
    fun testUsedCacheValidationScalarPropCache() {
        val raw = RecordingCache<Any, Any?>(bookType(), bookProp("bookName"))
        val cache = ExposedUsedCache(raw, null)
        cache.validate("name")
        assertFailsWith<IllegalArgumentException> { cache.validate(null) }
        assertFailsWith<IllegalArgumentException> { cache.validate(bookEntity()) }
        assertFailsWith<IllegalArgumentException> { cache.validate(listOf("a")) }
    }

    @Test
    fun testUsedCacheValidationNullablePropCacheAllowsNull() {
        val raw = RecordingCache<Any, Any?>(bookType(), bookProp("bookDescription"))
        val cache = ExposedUsedCache(raw, null)
        cache.validate(null)
        cache.validate("description")
        assertFailsWith<IllegalArgumentException> { cache.validate(bookEntity()) }
    }

    @Test
    fun testUsedCacheValidationReferencePropCache() {
        val raw = RecordingCache<Any, Any?>(bookType(), bookProp("store"))
        val cache = ExposedUsedCache(raw, null)
        cache.validate(2L)
        cache.validate(null)
        assertFailsWith<IllegalArgumentException> { cache.validate(storeEntity()) }
        assertFailsWith<IllegalArgumentException> { cache.validate(listOf(2L)) }
    }

    @Test
    fun testParameterizedUsedCacheValidationUsesSameRules() {
        val raw = ParameterizedRecordingCache<Any, Any?>(bookType(), bookProp("bookName"))
        val cache = ExposedParameterizedUsedCache(raw, null)
        cache.validate("name")
        assertFailsWith<IllegalArgumentException> { cache.validate(bookEntity()) }
    }

    @Test
    fun testUsedCacheExportHidesCacheWhileLoading() {
        val raw = RecordingCache<Long, String>(bookType())
        val cache = UsedCacheImpl.wrap(raw, null)!!
        assertSame(cache, UsedCacheImpl.export(cache))
        val exposed = ExposedUsedCache(raw as Cache<Any, Any?>, null)
        assertNull(exposed.loadingBlock { UsedCacheImpl.export(exposed) })
        assertSame(exposed, UsedCacheImpl.export(exposed))
    }

    @Test
    fun testCachesImplEmptyAndLookups() {
        val triggers = TestTriggers()
        val empty = CachesImpl(triggers, emptyMap(), emptyMap(), null, null)
        assertTrue(CachesImpl.isEmpty(empty))
        assertNull(empty.getObjectCache<Long, String>(bookType()))
        assertNull(empty.getPropertyCache<Long, String>(bookProp("bookName")))
        assertNull(empty.abandonedCallback)

        val objCache = RecordingCache<Long, String>(bookType())
        val propCache = RecordingCache<Long, String>(bookType(), bookProp("bookName"))
        val caches = CachesImpl(
            triggers,
            mapOf(bookType() to objCache),
            mapOf(bookProp("bookName") to propCache),
            null,
            null
        )
        assertFalse(CachesImpl.isEmpty(caches))
        assertNotNull(caches.getObjectCache<Long, String>(bookType()))
        assertNotNull(caches.getPropertyCache<Long, String>(bookProp("bookName")))
    }

    @Test
    fun testCachesImplDisableConfig() {
        val triggers = TestTriggers()
        val objCache = RecordingCache<Long, String>(bookType())
        val storeCache = RecordingCache<Long, String>(storeType())
        val propCache = RecordingCache<Long, String>(bookType(), bookProp("store"))
        val base = CachesImpl(
            triggers,
            mapOf(bookType() to objCache, storeType() to storeCache),
            mapOf(bookProp("store") to propCache),
            null,
            null
        )
        assertFalse(CachesImpl.isEmpty(base))

        val allDisabled = CachesImpl(base, CacheDisableConfig().apply { disableAll() })
        assertNull(allDisabled.getObjectCache<Long, String>(bookType()))
        assertNull(allDisabled.getPropertyCache<Long, String>(bookProp("store")))

        val typeDisabled = CacheDisableConfig().apply { disable(platformClassOf(CommonSqlBook::class)) }
        val disabledByType = CachesImpl(base, typeDisabled)
        assertNull(disabledByType.getObjectCache<Long, String>(bookType()))
        assertTrue(disabledByType.getPropertyCache<Long, String>(bookProp("store")) != null)
        assertTrue(disabledByType.getObjectCache<Long, String>(storeType()) != null)

        val targetTypeDisabled = CacheDisableConfig().apply { disable(storeType()) }
        val disabledByTargetType = CachesImpl(base, targetTypeDisabled)
        assertNull(disabledByTargetType.getPropertyCache<Long, String>(bookProp("store")))

        val propDisabled = CacheDisableConfig().apply { disable(bookProp("store")) }
        val disabledByProp = CachesImpl(base, propDisabled)
        assertNull(disabledByProp.getPropertyCache<Long, String>(bookProp("store")))
        assertTrue(disabledByProp.getObjectCache<Long, String>(bookType()) != null)
    }

    @Test
    fun testCachesImplObjectCacheInvalidatedByEntityEvent() {
        val triggers = TestTriggers(isTransaction = false)
        val raw = RecordingCache<Long, String>(bookType())
        val caches = CachesImpl(triggers, mapOf(bookType() to raw), emptyMap(), null, null)
        assertEquals(1, triggers.entityListeners.size)
        assertNotNull(caches.getObjectCache<Long, String>(bookType()))
        triggers.fireEntityEvict(bookType(), 10L, null, "reason")
        assertEquals(listOf(10L), raw.deletedKeys.single())
        assertEquals(listOf<Any?>("reason"), raw.deleteReasons)
    }

    @Test
    fun testCachesImplObjectCacheIgnoresWrongTransactionMode() {
        val triggers = TestTriggers(isTransaction = true)
        val raw = RecordingCache<Long, String>(bookType())
        CachesImpl(triggers, mapOf(bookType() to raw), emptyMap(), null, null)
        triggers.fireEntityEvict(bookType(), 10L, null, "reason")
        assertTrue(raw.deletedKeys.isEmpty())
    }

    @Test
    fun testCachesImplAssociationCacheInvalidatedByAssociationEvent() {
        val triggers = TestTriggers(isTransaction = false)
        val prop = bookProp("store")
        val raw = RecordingCache<Long, String>(bookType(), prop)
        CachesImpl(triggers, emptyMap(), mapOf(prop to raw), null, null)
        assertEquals(1, triggers.associationListeners.size)
        triggers.fireAssociationEvict(prop, 7L, null, "a")
        assertEquals(listOf(7L), raw.deletedKeys.single())
        assertEquals(listOf<Any?>("a"), raw.deleteReasons)
    }

    @Test
    fun testCachesImplAssociationCacheIgnoresWrongTransactionMode() {
        val triggers = TestTriggers(isTransaction = true)
        val prop = bookProp("store")
        val raw = RecordingCache<Long, String>(bookType(), prop)
        CachesImpl(triggers, emptyMap(), mapOf(prop to raw), null, null)
        triggers.fireAssociationEvict(prop, 7L, null, null)
        assertTrue(raw.deletedKeys.isEmpty())
    }

    @Test
    fun testCachesImplWrapPropCacheRequiresProp() {
        val triggers = TestTriggers()
        val raw = RecordingCache<Long, String>(bookType(), null)
        assertFailsWith<IllegalArgumentException> {
            CachesImpl(triggers, emptyMap(), mapOf(bookProp("store") to raw), null, null)
        }
    }

    @Test
    fun testCachesImplIsAffectedByEventConnectionMode() {
        val caches = CachesImpl(TestTriggers(isTransaction = false), emptyMap(), emptyMap(), null, null)
        assertTrue(caches.isAffectedBy(TestDatabaseEvent(null)))

        val txCaches = CachesImpl(TestTriggers(isTransaction = true), emptyMap(), emptyMap(), null, null)
        assertFalse(txCaches.isAffectedBy(TestDatabaseEvent(null)))
    }

    @Test
    fun testCachesImplAbandonedCallback() {
        val callback = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        val caches = CachesImpl(TestTriggers(), emptyMap(), emptyMap(), null, callback)
        assertSame(callback, caches.abandonedCallback)
    }

    @Test
    fun testCachesImplGetOperator() {
        val operator = TestOperator()
        val caches = CachesImpl(TestTriggers(), emptyMap(), emptyMap(), operator, null)
        assertSame(operator, caches.getOperator())
    }

    @Test
    fun testCacheTrackerInvalidateEventConstructors() {
        val type = bookType()
        val event = CacheTracker.InvalidateEvent(type, listOf(1L, 2L))
        assertSame(type, event.type)
        assertNull(event.prop)
        assertEquals(listOf(1L, 2L), event.ids.toList())
        assertTrue(event.toString().contains("[1, 2]"))
    }

    @Test
    fun testCacheTrackerInvalidateEventWithProp() {
        val prop = bookProp("store")
        val event = CacheTracker.InvalidateEvent(prop, listOf(3L))
        assertSame(bookType(), event.type)
        assertSame(prop, event.prop)
        assertEquals(listOf(3L), event.ids.toList())
        assertTrue(event.toString().contains("store"))
    }

    @Test
    fun testCacheTrackerInvalidateEventRejectsWrongIdType() {
        assertFailsWith<IllegalArgumentException> {
            CacheTracker.InvalidateEvent(bookType(), listOf("not-long"))
        }
        assertFailsWith<IllegalArgumentException> {
            CacheTracker.InvalidateEvent(bookType(), listOf(null))
        }
        assertFailsWith<IllegalArgumentException> {
            CacheTracker.InvalidateEvent(bookProp("store"), listOf(1))
        }
    }

    @Test
    fun testAbstractCacheTrackerListenersAndFirer() {
        val tracker = TestTracker()
        val events = mutableListOf<CacheTracker.InvalidateEvent>()
        val listener = CacheTracker.InvalidationListener { events += it }
        var reconnects = 0
        val reconnectListener = object : CacheTracker.ReconnectListener {
            override fun onReconnect() { reconnects++ }
        }
        tracker.addInvalidateListener(null)
        tracker.addInvalidateListener(listener)
        tracker.addReconnectListener(null)
        tracker.addReconnectListener(reconnectListener)
        val event = CacheTracker.InvalidateEvent(bookType(), listOf(1L))
        tracker.firer().invalidate(event)
        tracker.firer().reconnect()
        assertEquals(listOf(event), events)
        assertEquals(1, reconnects)
        tracker.removeInvalidateListener(listener)
        tracker.removeReconnectListener(reconnectListener)
        tracker.firer().invalidate(event)
        tracker.firer().reconnect()
        assertEquals(1, events.size)
        assertEquals(1, reconnects)
    }

    @Test
    fun testAbstractCacheTrackerPublisherPublishes() {
        val tracker = TestTracker()
        val event = CacheTracker.InvalidateEvent(bookType(), listOf(9L))
        tracker.publisher().invalidate(event)
        assertEquals(listOf(event), tracker.published)
    }

    @Test
    fun testAbstractCacheTrackerRethrowsFirstRuntimeFailure() {
        val tracker = TestTracker()
        val calls = mutableListOf<String>()
        tracker.addInvalidateListener(CacheTracker.InvalidationListener {
            calls += "first"
            throw IllegalStateException("first")
        })
        tracker.addInvalidateListener(CacheTracker.InvalidationListener { calls += "second" })
        val error = assertFailsWith<IllegalStateException> {
            tracker.firer().invalidate(CacheTracker.InvalidateEvent(bookType(), listOf(1L)))
        }
        assertEquals("first", error.message)
        assertEquals(listOf("first", "second"), calls)
    }

    @Test
    fun testCacheTracingModesAndSimpleBinderDefaults() {
        val binder = object : org.babyfish.jimmer.sql.cache.chain.SimpleBinder<String, String> {
            override fun type(): ImmutableType? = null
            override fun prop(): ImmutableProp? = null
            override fun getAll(keys: Collection<String>): Map<String, String> = emptyMap()
            override fun setAll(map: Map<String, String>) {}
            override fun deleteAll(keys: Collection<String>, reason: Any?) {}
        }
        assertNull(binder.type())
        assertNull(binder.prop())
        assertEquals(org.babyfish.jimmer.sql.cache.chain.Binder.TrackingMode.NONE, binder.tracingMode())
        assertEquals(
            listOf("NONE", "CONSUMER", "PRODUCER"),
            org.babyfish.jimmer.sql.cache.chain.Binder.TrackingMode.entries.map { it.name }
        )
    }

    @Test
    fun testCacheOperatorSuspendingFlagAndDelegation() {
        assertFalse(CacheOperator.isSuspending())
        var observed = false
        CacheOperator.suspending(org.babyfish.jimmer.sql.compat.PlatformRunnable {
            observed = CacheOperator.isSuspending()
            CacheOperator.suspending(org.babyfish.jimmer.sql.compat.PlatformRunnable {
                assertTrue(CacheOperator.isSuspending())
            })
        })
        assertTrue(observed)
        assertFalse(CacheOperator.isSuspending())
    }

    @Test
    fun testCacheFactoryAndKCacheFactoryDefaults() {
        val factory = object : CacheFactory {}
        assertNull(factory.createObjectCache(bookType()))
        assertNull(factory.createAssociatedIdCache(bookProp("store")))
        assertNull(factory.createAssociatedIdListCache(bookProp("store")))
        assertNull(factory.createResolverCache(bookProp("store")))
        val kFactory = object : org.babyfish.jimmer.sql.kt.cache.KCacheFactory {}
        assertNull(kFactory.createObjectCache(bookType()))
        assertNull(kFactory.createAssociatedIdCache(bookProp("store")))
        assertNull(kFactory.createAssociatedIdListCache(bookProp("store")))
        assertNull(kFactory.createResolverCache(bookProp("store")))
    }

    @Test
    fun testCacheConfigSettersRejectInvalidProps() {
        val config = CacheConfig()
        assertFailsWith<IllegalArgumentException> {
            config.setAssociatedIdCache(bookProp("bookName"), RecordingCache<Long, Long>(bookType()))
        }
        assertFailsWith<IllegalArgumentException> {
            config.setAssociatedIdListCache(bookProp("store"), null)
        }
        assertFailsWith<IllegalArgumentException> {
            config.setCalculatedCache(bookProp("bookName"), null)
        }
        assertFailsWith<IllegalArgumentException> {
            config.setAssociatedIdCache(storeType().getProp("storeName"), null)
        }
    }

    @Test
    fun testCacheConfigSetCacheFactoryAndProviderAcceptsNull() {
        val config = CacheConfig()
        assertSame(config, config.setCacheFactory(null))
        assertSame(config, config.setCacheFactoryProvider(null))
        assertSame(config, config.setCacheOperator(null))
        assertSame(config, config.addAbandonedCallback(null))
        assertSame(config, config.addAbandonedCallbacks(listOf(null, null)))
    }

    @Test
    fun testCacheConfigSetCacheOperatorAndCallbacks() {
        val op = TestOperator()
        val callback = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: CacheAbandonedCallback.Reason) {}
        }
        val config = CacheConfig()
        assertSame(config, config.setCacheOperator(op))
        assertSame(config, config.addAbandonedCallback(callback))
        assertSame(config, config.addAbandonedCallbacks(listOf(callback)))
    }

    @Test
    fun testCacheConfigSetObjectCacheRejectsParameterizedCache() {
        val config = CacheConfig()
        val cache = ParameterizedRecordingCache<Long, CommonSqlBook>(bookType(), null)
        assertFailsWith<IllegalArgumentException> {
            config.setObjectCache(platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>, cache)
        }
    }

    @Test
    fun testCacheConfigSetObjectCacheAndTypedProps() {
        val config = CacheConfig()
        val objectCache = RecordingCache<Long, CommonSqlBook>(bookType())
        assertSame(
            config,
            config.setObjectCache(platformClassOf(CommonSqlBook::class) as PlatformClass<CommonSqlBook>, objectCache)
        )
        assertSame(config, config.addAbandonedCallback(null))
    }
}
