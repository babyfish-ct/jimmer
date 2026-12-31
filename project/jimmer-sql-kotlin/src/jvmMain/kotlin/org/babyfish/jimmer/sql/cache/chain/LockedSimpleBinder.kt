package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheLocker
import java.time.Duration

class LockedSimpleBinder<K, V>(
    raw: LockableBinder<K, V>,
    locker: CacheLocker,
    waitDuration: Duration?,
    leaseDuration: Duration?
) : SimpleBinder<K, V>, LockedBinder<K, V> {

    private val raw: LockableBinder<K, V>

    private val locker: CacheLocker

    private val waitDuration: Duration?

    private val leaseDuration: Duration?

    init {
        var unwrapped: LockableBinder<K, V> = raw
        if (unwrapped is LockedBinder<*, *>) {
            unwrapped = unwrapped.unwrap() as LockableBinder<K, V>
        }
        if (unwrapped is SimpleBinder.Parameterized<*, *>) {
            throw IllegalArgumentException(
                "The raw binder cannot be \"" + SimpleBinder.Parameterized::class.java.name + "\""
            )
        }
        this.raw = unwrapped
        this.locker = locker
        this.waitDuration = waitDuration
        this.leaseDuration = leaseDuration
    }

    override fun unwrap(): LockableBinder<K, V> = raw

    override fun locker(): CacheLocker = locker

    override fun waitDuration(): Duration? = waitDuration

    override fun leaseDuration(): Duration? = leaseDuration

    override fun type(): ImmutableType? = raw.type()

    override fun prop(): ImmutableProp? = raw.prop()

    override fun tracingMode(): Binder.TrackingMode = raw.tracingMode()

    override fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
        raw.getAll(keys)

    override fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>) {
        raw.setAll(map)
    }

    override fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?) {
        raw.deleteAll(keys, reason)
    }
}
