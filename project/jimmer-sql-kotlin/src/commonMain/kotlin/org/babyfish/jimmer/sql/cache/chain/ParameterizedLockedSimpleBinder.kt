package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.compat.PlatformDuration
import org.babyfish.jimmer.compat.zeroDuration
import org.babyfish.jimmer.sql.compat.PlatformSortedMap

class ParameterizedLockedSimpleBinder<K, V>(
    raw: LockableBinder.Parameterized<K, V>,
    locker: CacheLocker,
    waitDuration: PlatformDuration?,
    leaseDuration: PlatformDuration?
) : SimpleBinder.Parameterized<K, V>, LockedBinder<K, V> {

    private val raw: LockableBinder.Parameterized<K, V>

    private val locker: CacheLocker

    private val waitDuration: PlatformDuration?

    private val leaseDuration: PlatformDuration?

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

    override fun waitDuration(): PlatformDuration? = waitDuration

    override fun leaseDuration(): PlatformDuration? = leaseDuration

    override fun type(): ImmutableType? = raw.type()

    override fun prop(): ImmutableProp? = raw.prop()

    override fun tracingMode(): Binder.TrackingMode = raw.tracingMode()

    override fun getAll(
        keys: Collection<K>,
        parameterMap: PlatformSortedMap<String, Any>
    ): Map<K, V> =
        raw.getAll(keys, parameterMap)

    override fun setAll(
        map: Map<K, V>,
        parameterMap: PlatformSortedMap<String, Any>
    ) {
        raw.setAll(map, parameterMap)
    }

    override fun deleteAll(keys: Collection<K>, reason: Any?) {
        raw.deleteAll(keys, reason)
    }
}
