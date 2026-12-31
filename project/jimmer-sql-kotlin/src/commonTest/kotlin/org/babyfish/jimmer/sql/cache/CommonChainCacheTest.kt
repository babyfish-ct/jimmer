package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.cache.chain.Binder
import org.babyfish.jimmer.sql.cache.chain.CacheChain
import org.babyfish.jimmer.sql.cache.chain.ChainCacheBuilder
import org.babyfish.jimmer.sql.cache.chain.ChainCacheImpl
import org.babyfish.jimmer.sql.cache.chain.LoadingBinder
import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import org.babyfish.jimmer.sql.cache.chain.LockedSimpleBinder
import org.babyfish.jimmer.sql.cache.chain.ParameterizedChainCacheImpl
import org.babyfish.jimmer.sql.cache.chain.ParameterizedLockedSimpleBinder
import org.babyfish.jimmer.sql.cache.chain.SimpleBinder
import org.babyfish.jimmer.compat.durationOfMinutes
import org.babyfish.jimmer.compat.zeroDuration
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.compat.emptyPlatformSortedMap
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.by
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun bookType(): ImmutableType = (new(CommonSqlBook::class).by {
    bookId = 1L
    bookName = "b"
    bookEdition = 1
    bookState = CommonSqlBookState.ACTIVE
} as ImmutableSpi).__type()

private fun bookProp(name: String): ImmutableProp = bookType().getProp(name)

private class RecordingLoadingBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?,
    private val values: MutableMap<String, String> = linkedMapOf(),
    private val calls: MutableList<String>? = null
) : LoadingBinder<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    var initializedChain: CacheChain<String, String>? = null
    val deleted = mutableListOf<Pair<Collection<String>, Any?>>()
    var getCalls = 0

    override fun initialize(chain: CacheChain<String, String>) {
        initializedChain = chain
        calls?.add("init-loading")
    }

    override fun getAll(keys: Collection<String>): Map<String, String> {
        getCalls++
        return keys.mapNotNull { key -> values[key]?.let { key to it } }.toMap()
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deleted += keys.toList() to reason
    }
}

private class RecordingParameterizedLoadingBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?,
    private val calls: MutableList<String>? = null
) : LoadingBinder.Parameterized<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    var initializedChain: CacheChain.Parameterized<String, String>? = null
    val deleted = mutableListOf<Pair<Collection<String>, Any?>>()
    var parameterGetCalls = 0

    override fun initialize(chain: CacheChain.Parameterized<String, String>) {
        initializedChain = chain
        calls?.add("init-parameterized-loading")
    }

    override fun getAll(keys: Collection<String>): Map<String, String> =
        keys.associateWith { "plain:$it" }

    override fun getAll(
        keys: Collection<String>,
        parameterMap: PlatformSortedMap<String, Any>
    ): Map<String, String> {
        parameterGetCalls++
        return keys.associateWith { "${parameterMap["tenant"]}:$it" }
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deleted += keys.toList() to reason
    }
}

private class RecordingSimpleBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?,
    private val values: MutableMap<String, String> = linkedMapOf(),
    private val calls: MutableList<String>? = null
) : SimpleBinder<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    val deleted = mutableListOf<Pair<Collection<String>, Any?>>()
    var setAllCalls = 0
    var tracing = Binder.TrackingMode.NONE

    override fun tracingMode(): Binder.TrackingMode = tracing
    override fun getAll(keys: Collection<String>): Map<String, String> =
        keys.mapNotNull { key -> values[key]?.let { key to it } }.toMap()

    override fun setAll(map: Map<String, String>) {
        setAllCalls++
        values.putAll(map)
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deleted += keys.toList() to reason
        keys.forEach { values.remove(it) }
    }
}

private class RecordingParameterizedSimpleBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?,
    private val calls: MutableList<String>? = null
) : SimpleBinder.Parameterized<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    val deleted = mutableListOf<Pair<Collection<String>, Any?>>()
    val setAllParameters = mutableListOf<Map<String, Any>>()
    var plainSetAllCalls = 0

    override fun getAll(keys: Collection<String>): Map<String, String> =
        keys.associateWith { "plain:$it" }

    override fun setAll(map: Map<String, String>) {
        plainSetAllCalls++
    }

    override fun getAll(
        keys: Collection<String>,
        parameterMap: PlatformSortedMap<String, Any>
    ): Map<String, String> = keys.associateWith { "${parameterMap["tenant"]}:$it" }

    override fun setAll(
        map: Map<String, String>,
        parameterMap: PlatformSortedMap<String, Any>
    ) {
        setAllParameters += parameterMap.toMap()
    }

    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deleted += keys.toList() to reason
    }
}

private class RecordingLockableBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?,
    private val calls: MutableList<String>? = null,
    private val tracing: Binder.TrackingMode = Binder.TrackingMode.NONE,
    private val prefix: String = "prefix"
) : LockableBinder<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    override fun keyPrefix(): String = prefix
    val deleted = mutableListOf<Pair<Collection<String>, Any?>>()
    val locked = mutableListOf<Pair<Set<*>, Any?>>()

    override fun tracingMode(): Binder.TrackingMode = tracing
    override fun getAll(keys: Collection<String>): Map<String, String> =
        keys.associateWith { "v:$it" }

    override fun setAll(map: Map<String, String>) {}
    override fun deleteAll(keys: Collection<String>, reason: Any?) {
        deleted += keys.toList() to reason
    }
}

private class RecordingLockableParameterizedBinder(
    private val binderType: ImmutableType?,
    private val binderProp: ImmutableProp?
) : LockableBinder.Parameterized<String, String> {
    override fun type(): ImmutableType? = binderType
    override fun prop(): ImmutableProp? = binderProp
    override fun keyPrefix(): String = "prefix"
    override fun getAll(keys: Collection<String>): Map<String, String> =
        keys.associateWith { "v:$it" }

    override fun setAll(map: Map<String, String>) {}
    override fun getAll(
        keys: Collection<String>,
        parameterMap: PlatformSortedMap<String, Any>
    ): Map<String, String> = keys.associateWith { "${parameterMap["tenant"]}:$it" }

    override fun setAll(map: Map<String, String>, parameterMap: PlatformSortedMap<String, Any>) {}
    override fun deleteAll(keys: Collection<String>, reason: Any?) {}
}

private class RecordingLocker(
    private val locked: Boolean = true,
    private val failure: Exception? = null
) : CacheLocker {
    var invocations = 0
    var lastBinder: LockableBinder<*, *>? = null
    var lastMissedKeys: Set<*>? = null
    var lastWait: Any? = null
    var lastLease: Any? = null

    override fun locking(
        binder: LockableBinder<*, *>,
        missedKeys: Set<*>,
        waitingDuration: org.babyfish.jimmer.compat.PlatformDuration?,
        lockingDuration: org.babyfish.jimmer.compat.PlatformDuration,
        action: CacheLocker.Action
    ) {
        invocations++
        lastBinder = binder
        lastMissedKeys = missedKeys
        lastWait = waitingDuration
        lastLease = lockingDuration
        if (failure != null) throw failure
        action.execute(locked)
    }
}

class CommonChainCacheTest {

    @Test
    fun testBuilderEmptyBuildsNull() {
        val builder = ChainCacheBuilder<String, String>()
        val cache: Cache<String, String>? = builder.build()
        assertNull(cache)
    }

    @Test
    fun testBuilderIgnoresNullBinders() {
        val builder = ChainCacheBuilder<String, String>()
        assertSame(builder, builder.add(null as LoadingBinder<String, String>?))
        assertSame(builder, builder.add(null as SimpleBinder<String, String>?))
        assertSame(builder, builder.add(null as LoadingBinder.Parameterized<String, String>?))
        val cache: Cache<String, String>? = builder.build()
        assertNull(cache)
    }

    @Test
    fun testBuilderNormalLoadingBinderBuildsChainCache() {
        val binder = RecordingLoadingBinder(bookType(), bookProp("bookName"))
        val cache = ChainCacheBuilder<String, String>().add(binder).build()
        assertTrue(cache is ChainCacheImpl<*, *>)
        assertEquals(bookType(), cache.type())
        assertEquals(bookProp("bookName"), cache.prop())
        assertTrue(binder.initializedChain != null)
    }

    @Test
    fun testBuilderNormalSimpleBinderBuildsChainCache() {
        val binder = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val cache = ChainCacheBuilder<String, String>().add(binder).build()
        assertTrue(cache is ChainCacheImpl<*, *>)
        assertEquals(bookType(), cache.type())
        assertEquals(bookProp("bookName"), cache.prop())
    }

    @Test
    fun testBuilderParameterizedBinderBuildsParameterizedChainCache() {
        val binder = RecordingParameterizedLoadingBinder(bookType(), bookProp("bookName"))
        val cache = ChainCacheBuilder<String, String>().add(binder).build()
        assertTrue(cache is ParameterizedChainCacheImpl<*, *>)
        assertTrue(cache is Cache.Parameterized<*, *>)
        assertTrue(binder.initializedChain != null)
    }

    @Test
    fun testBuilderMixedParameterizedAndNormalBindersFail() {
        val normal = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val param = RecordingParameterizedSimpleBinder(bookType(), bookProp("bookName"))
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(normal).add(param)
        }
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(param).add(normal)
        }
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(normal).add(RecordingParameterizedLoadingBinder(bookType(), bookProp("bookName")))
        }
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(RecordingParameterizedLoadingBinder(bookType(), bookProp("bookName"))).add(normal)
        }
    }

    @Test
    fun testBuilderLockableMustComeAfterNonLockable() {
        val locked = LockedSimpleBinder(
            RecordingLockableBinder(bookType(), bookProp("bookName")),
            RecordingLocker(),
            null,
            null
        )
        val simple = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(locked).add(simple)
        }
        assertFailsWith<IllegalStateException> {
            ChainCacheBuilder<String, String>().add(locked).add(RecordingLoadingBinder(bookType(), bookProp("bookName")))
        }
    }

    @Test
    fun testBuilderLockableFirstThenSimpleAllowed() {
        val lockable = RecordingLockableBinder(bookType(), bookProp("bookName"))
        val simple = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val cache = ChainCacheBuilder<String, String>().add(simple).add(lockable).build()
        assertTrue(cache is ChainCacheImpl<*, *>)
    }

    @Test
    fun testChainCacheTypeAndPropMustMatch() {
        val a = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val b = RecordingSimpleBinder(bookType(), bookProp("bookEdition"))
        assertFailsWith<IllegalArgumentException> {
            ChainCacheImpl<String, String>(listOf(a, b))
        }
        val c = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val d = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        assertEquals(bookProp("bookName"), ChainCacheImpl<String, String>(listOf(c, d)).prop())
    }

    @Test
    fun testChainCacheConstructorRejectsEmptyBinders() {
        assertFailsWith<IllegalArgumentException> {
            ChainCacheImpl<String, String>(emptyList())
        }
    }

    @Test
    fun testChainCacheDeleteAllPropagatesFromHeadToTail() {
        val calls = mutableListOf<String>()
        val loading = object : LoadingBinder<String, String> {
            override fun type(): ImmutableType? = bookType()
            override fun prop(): ImmutableProp? = bookProp("bookName")
            override fun initialize(chain: CacheChain<String, String>) {}
            override fun getAll(keys: Collection<String>): Map<String, String> = emptyMap()
            override fun deleteAll(keys: Collection<String>, reason: Any?) {
                calls += "loading:$keys:$reason"
            }
        }
        val simple = object : SimpleBinder<String, String> {
            override fun type(): ImmutableType? = bookType()
            override fun prop(): ImmutableProp? = bookProp("bookName")
            override fun getAll(keys: Collection<String>): Map<String, String> = emptyMap()
            override fun setAll(map: Map<String, String>) {}
            override fun deleteAll(keys: Collection<String>, reason: Any?) {
                calls += "simple:$keys:$reason"
            }
        }
        val cache = ChainCacheImpl<String, String>(listOf(loading, simple))
        cache.deleteAll(listOf("a", "b"), "r")
        assertEquals(listOf("simple:[a, b]:r", "loading:[a, b]:r"), calls)
    }

    @Test
    fun testChainCacheDeleteAllEmptyOnSimpleNodeStopsPropagation() {
        val calls = mutableListOf<String>()
        val simple = RecordingSimpleBinder(bookType(), bookProp("bookName"), calls = calls)
        val cache = ChainCacheImpl<String, String>(listOf(simple))
        cache.deleteAll(emptyList(), "r")
        assertTrue(simple.deleted.isEmpty())
    }

    @Test
    fun testChainCacheLoadingNodeDeleteAllEvenForEmptyKeys() {
        val loading = RecordingLoadingBinder(bookType(), bookProp("bookName"))
        val cache = ChainCacheImpl<String, String>(listOf(loading))
        cache.deleteAll(emptyList(), "r")
        assertEquals(1, loading.deleted.size)
    }

    @Test
    fun testChainCacheLoadingNodeInitializesWithNextChain() {
        val calls = mutableListOf<String>()
        val tail = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        val loading = RecordingLoadingBinder(bookType(), bookProp("bookName"), calls = calls)
        val cache = ChainCacheImpl<String, String>(listOf(loading, tail))
        assertTrue(loading.initializedChain != null)
        cache.deleteAll(listOf("k"), "r")
        assertEquals(1, loading.deleted.size)
        assertEquals(1, tail.deleted.size)
    }

    @Test
    fun testParameterizedChainCacheRequiresParameterizedBinder() {
        val normal = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        assertFailsWith<IllegalArgumentException> {
            ParameterizedChainCacheImpl<String, String>(listOf(normal))
        }
    }

    @Test
    fun testParameterizedChainCacheRejectsParameterizedBinderBeforeNormal() {
        val param = RecordingParameterizedSimpleBinder(bookType(), bookProp("bookName"))
        val normal = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        assertFailsWith<IllegalArgumentException> {
            ParameterizedChainCacheImpl<String, String>(listOf(param, normal))
        }
        // Parameterized binder after normal binder is accepted.
        val ok = ParameterizedChainCacheImpl<String, String>(listOf(normal, param))
        assertEquals(bookProp("bookName"), ok.prop())
    }

    @Test
    fun testParameterizedChainCacheLoadingAndSimpleDeleteAll() {
        val loading = RecordingParameterizedLoadingBinder(bookType(), bookProp("bookName"))
        val simple = RecordingParameterizedSimpleBinder(bookType(), bookProp("bookName"))
        val cache = ParameterizedChainCacheImpl<String, String>(listOf(loading, simple))
        cache.deleteAll(listOf("a"), "r")
        assertEquals(1, loading.deleted.size)
        assertEquals(1, simple.deleted.size)
        assertTrue(loading.initializedChain != null)
    }

    @Test
    fun testParameterizedLoadingBinderPlainAndParameterizedRead() {
        val binder = RecordingParameterizedLoadingBinder(bookType(), bookProp("bookName"))
        val cache = ParameterizedChainCacheImpl<String, String>(listOf(binder))
        assertEquals(mapOf("a" to "plain:a"), binder.getAll(listOf("a")))
        val params = org.babyfish.jimmer.sql.cache.ParameterMaps.of<String, Any>("tenant", "t1")
        assertEquals(mapOf("a" to "t1:a"), binder.getAll(listOf("a"), params))
        assertEquals(1, binder.parameterGetCalls)
        assertTrue(cache is Cache.Parameterized<*, *>)
    }

    @Test
    fun testLockableBinderLockReturnsSelfWithoutLocker() {
        val binder = RecordingLockableBinder(bookType(), bookProp("bookName"))
        assertSame(binder, binder.hardLock(null, null))
        assertSame(binder, binder.softLock(null, null))
        assertSame(binder, binder.lock(null, null, null))
    }

    @Test
    fun testLockableBinderLockWrapsSimpleBinder() {
        val binder = RecordingLockableBinder(bookType(), bookProp("bookName"))
        val locker = RecordingLocker()
        val locked = binder.hardLock(locker, org.babyfish.jimmer.compat.durationOfMinutes(1))
        assertTrue(locked is LockedSimpleBinder<*, *>)
        val cast = locked as LockedSimpleBinder<String, String>
        assertSame(binder, cast.unwrap())
        assertSame(locker, cast.locker())
        assertNull(cast.waitDuration())
        assertEquals(org.babyfish.jimmer.compat.durationOfMinutes(1), cast.leaseDuration())
        assertEquals(bookType(), cast.type())
        assertEquals(bookProp("bookName"), cast.prop())
    }

    @Test
    fun testLockableBinderSoftLockUsesZeroWait() {
        val binder = RecordingLockableBinder(bookType(), bookProp("bookName"))
        val locker = RecordingLocker()
        val locked = binder.softLock(locker, null)
        assertTrue(locked is LockedSimpleBinder<*, *>)
        assertEquals(zeroDuration(), (locked as LockedSimpleBinder<String, String>).waitDuration())
        assertNull(locked.leaseDuration())
    }

    @Test
    fun testParameterizedLockableBinderLockWrapsParameterizedBinder() {
        val binder = RecordingLockableParameterizedBinder(bookType(), bookProp("bookName"))
        val locker = RecordingLocker()
        val locked = binder.lock(locker, null, org.babyfish.jimmer.compat.durationOfMinutes(1))
        assertTrue(locked is ParameterizedLockedSimpleBinder<*, *>)
        val cast = locked as ParameterizedLockedSimpleBinder<String, String>
        assertSame(binder, cast.unwrap())
        assertSame(locker, cast.locker())
        assertNull(cast.waitDuration())
        assertNotNullDuration(cast.leaseDuration())
        assertEquals(bookProp("bookName"), cast.prop())
    }

    private fun assertNotNullDuration(value: Any?) {
        assertTrue(value != null)
    }

    @Test
    fun testLockedSimpleBinderRejectsParameterizedRaw() {
        val raw = RecordingLockableParameterizedBinder(bookType(), bookProp("bookName"))
        assertFailsWith<IllegalArgumentException> {
            LockedSimpleBinder(raw, RecordingLocker(), null, null)
        }
    }

    @Test
    fun testLockedSimpleBinderDelegatesOperations() {
        val raw = RecordingLockableBinder(bookType(), bookProp("bookName"))
        raw.deleted += listOf("old") to "r0"
        val locked = LockedSimpleBinder(raw, RecordingLocker(), null, null)
        assertEquals(mapOf("a" to "v:a"), locked.getAll(listOf("a")))
        locked.setAll(mapOf("a" to "x"))
        assertEquals(1, raw.deleted.size)
        locked.deleteAll(listOf("a"), "r")
        assertEquals(2, raw.deleted.size)
        assertEquals(listOf("a"), raw.deleted[1].first)
        assertEquals(bookType(), locked.type())
        assertEquals(bookProp("bookName"), locked.prop())
        assertEquals(Binder.TrackingMode.NONE, locked.tracingMode())
    }

    @Test
    fun testLockedSimpleBinderDelegatesTracingMode() {
        val raw = RecordingLockableBinder(
            bookType(),
            bookProp("bookName"),
            tracing = Binder.TrackingMode.CONSUMER
        )
        val locked = LockedSimpleBinder(raw, RecordingLocker(), null, null)
        assertEquals(Binder.TrackingMode.CONSUMER, locked.tracingMode())
        assertEquals(bookType(), locked.type())
    }

    @Test
    fun testParameterizedLockedSimpleBinderDelegatesOperations() {
        val raw = RecordingLockableParameterizedBinder(bookType(), bookProp("bookName"))
        val locked = ParameterizedLockedSimpleBinder(raw, RecordingLocker(), null, null)
        val params = org.babyfish.jimmer.sql.cache.ParameterMaps.of<String, Any>("tenant", "t")
        assertEquals(mapOf("a" to "t:a"), locked.getAll(listOf("a"), params))
        assertEquals(mapOf("a" to "null:a"), locked.getAll(listOf("a")))
        locked.setAll(mapOf("a" to "x"), params)
        locked.setAll(mapOf("a" to "x"))
        locked.deleteAll(listOf("a"), null)
        assertEquals(bookType(), locked.type())
        assertEquals(bookProp("bookName"), locked.prop())
        assertEquals(Binder.TrackingMode.NONE, locked.tracingMode())
    }

    @Test
    fun testLockedBinderAccessorsForWaitAndLease() {
        val raw = RecordingLockableBinder(bookType(), bookProp("bookName"))
        val wait = org.babyfish.jimmer.compat.durationOfMinutes(2)
        val lease = org.babyfish.jimmer.compat.durationOfMinutes(3)
        val locked = LockedSimpleBinder(raw, RecordingLocker(), wait, lease)
        assertEquals(wait, locked.waitDuration())
        assertEquals(lease, locked.leaseDuration())
    }

    @Test
    fun testParameterizedLockedBinderAccessorsForWaitAndLease() {
        val raw = RecordingLockableParameterizedBinder(bookType(), bookProp("bookName"))
        val wait = org.babyfish.jimmer.compat.durationOfMinutes(2)
        val lease = org.babyfish.jimmer.compat.durationOfMinutes(3)
        val locked = ParameterizedLockedSimpleBinder(raw, RecordingLocker(), wait, lease)
        assertEquals(wait, locked.waitDuration())
        assertEquals(lease, locked.leaseDuration())
    }

    @Test
    fun testCacheLockerActionLockedFlag() {
        var observed: Boolean? = null
        val locker = RecordingLocker(locked = false)
        locker.locking(
            RecordingLockableBinder(bookType(), bookProp("bookName")),
            setOf("a"),
            null,
            zeroDuration(),
            object : CacheLocker.Action {
                override fun execute(locked: Boolean) { observed = locked }
            }
        )
        assertEquals(false, observed)
        assertEquals(1, locker.invocations)
        assertEquals(setOf("a"), locker.lastMissedKeys)
    }

    @Test
    fun testParameterizedSimpleBinderDefaults() {
        val binder = RecordingParameterizedSimpleBinder(bookType(), bookProp("bookName"))
        val params = org.babyfish.jimmer.sql.cache.ParameterMaps.of<String, Any>("tenant", "t")
        assertEquals(mapOf("a" to "t:a"), binder.getAll(listOf("a"), params))
        binder.setAll(mapOf("a" to "x"), params)
        assertEquals(1, binder.setAllParameters.size)
        assertEquals("t", binder.setAllParameters[0]["tenant"])
        assertEquals(mapOf("a" to "plain:a"), binder.getAll(listOf("a")))
        binder.setAll(mapOf("a" to "x"))
        assertEquals(1, binder.plainSetAllCalls)
        binder.deleteAll(listOf("a"), "r")
        assertEquals(1, binder.deleted.size)
    }

    @Test
    fun testLoadingBinderParameterizedPlainGetDefaultFallsBackToParameterized() {
        val binder = object : LoadingBinder.Parameterized<String, String> {
            override fun type(): ImmutableType? = null
            override fun prop(): ImmutableProp? = null
            override fun initialize(chain: CacheChain.Parameterized<String, String>) {}
            override fun getAll(keys: Collection<String>): Map<String, String> {
                return emptyPlatformSortedMap<String, Any>().let { params -> getAll(keys, params) }
            }
            override fun getAll(
                keys: Collection<String>,
                parameterMap: PlatformSortedMap<String, Any>
            ): Map<String, String> = keys.associateWith { it.uppercase() }
            override fun deleteAll(keys: Collection<String>, reason: Any?) {}
        }
        assertEquals(mapOf("a" to "A"), binder.getAll(listOf("a")))
    }

    @Test
    fun testBinderTrackingModeValues() {
        assertEquals(listOf("NONE", "CONSUMER", "PRODUCER"), Binder.TrackingMode.entries.map { it.name })
        val binder = RecordingSimpleBinder(bookType(), bookProp("bookName"))
        assertEquals(Binder.TrackingMode.NONE, binder.tracingMode())
        binder.tracing = Binder.TrackingMode.PRODUCER
        assertEquals(Binder.TrackingMode.PRODUCER, binder.tracingMode())
    }

    @Test
    fun testSimpleBinderWithoutTransactionMetadata() {
        val binder = RecordingSimpleBinder(null, null)
        assertNull(binder.type())
        assertNull(binder.prop())
        assertTrue(binder.getAll(listOf("a")).isEmpty())
        binder.setAll(mapOf("a" to "b"))
        assertEquals(1, binder.setAllCalls)
        binder.deleteAll(listOf("a"), "r")
        assertEquals(1, binder.deleted.size)
    }
}
