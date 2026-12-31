package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheLocker
import java.time.Duration
import java.util.SortedMap

class ParameterizedLockedSimpleBinder<K, V>(
    raw: LockableBinder.Parameterized<K, V>,
    locker: CacheLocker,
    waitDuration: Duration?,
    leaseDuration: Duration?
) : SimpleBinder.Parameterized<K, V>, LockedBinder<K, V> {

    private val raw: LockableBinder.Parameterized<K, V>

    private val locker: CacheLocker

    private val waitDuration: Duration?

    private val leaseDuration: Duration?

    init {
        var unwrapped: LockableBinder.Parameterized<K, V> = raw
        if (unwrapped is LockedBinder<*, *>) {
            unwrapped = unwrapped.unwrap() as LockableBinder.Parameterized<K, V>
        }
        this.raw = unwrapped
        this.locker = locker
        this.waitDuration = waitDuration
        this.leaseDuration = leaseDuration
    }

    override fun unwrap(): LockableBinder.Parameterized<K, V> = raw

    override fun locker(): CacheLocker = locker

    override fun waitDuration(): Duration? = waitDuration

    override fun leaseDuration(): Duration? = leaseDuration

    override fun type(): ImmutableType? = raw.type()

    override fun prop(): ImmutableProp? = raw.prop()

    override fun tracingMode(): Binder.TrackingMode = raw.tracingMode()

    override fun getAll(
        keys: Collection<@JvmSuppressWildcards K>,
        parameterMap: SortedMap<String, Any>
    ): Map<K, V> =
        raw.getAll(keys, parameterMap)

    override fun setAll(
        map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>,
        parameterMap: SortedMap<String, Any>
    ) {
        raw.setAll(map, parameterMap)
    }

    override fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?) {
        raw.deleteAll(keys, reason)
    }
}
