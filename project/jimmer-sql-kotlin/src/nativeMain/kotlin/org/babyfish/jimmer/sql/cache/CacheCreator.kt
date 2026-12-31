package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.compat.PlatformDuration
import org.babyfish.jimmer.compat.durationOfMinutes
import org.babyfish.jimmer.compat.zeroDuration
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

actual interface CacheCreator {

    actual open fun withRemoteDuration(duration: PlatformDuration?): CacheCreator =
        withRemoteDuration(duration, DEFAULT_REMOTE_DURATION_RANDOM_PERCENT)

    actual fun withRemoteDuration(duration: PlatformDuration?, randomPercent: Int): CacheCreator

    actual open fun withLocalCache(maxSize: Int): CacheCreator =
        withLocalCache(maxSize, DEFAULT_LOCAL_DURATION)

    actual open fun withLocalCache(duration: PlatformDuration?): CacheCreator =
        withLocalCache(DEFAULT_LOCAL_CACHE_MAX_SIZE, duration)

    actual fun withLocalCache(maxSize: Int, duration: PlatformDuration?): CacheCreator

    actual open fun withoutLocalCache(): CacheCreator =
        withLocalCache(0, null)

    actual fun withLock(
        locker: CacheLocker?,
        waitDuration: PlatformDuration?,
        leaseDuration: PlatformDuration?
    ): CacheCreator

    actual open fun withHardLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator =
        withLock(locker, null, leaseDuration)

    actual open fun withSoftLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator =
        withLock(locker, zeroDuration(), leaseDuration)

    actual open fun withoutLock(): CacheCreator =
        withLock(null, null, null)

    actual fun withTracking(tracker: CacheTracker?): CacheCreator

    actual open fun withoutTracking(): CacheCreator =
        withTracking(null)

    actual open fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?
    ): CacheCreator =
        withMultiViewProperties(localMaximumSize, localDuration, null)

    actual fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?,
        remoteDuration: PlatformDuration?
    ): CacheCreator

    actual fun <K, V> createForObject(type: ImmutableType): Cache<K, V>

    actual fun <K, V> createForProp(prop: ImmutableProp, multiView: Boolean): Cache<K, V>

    actual companion object {
        actual val DEFAULT_REMOTE_DURATION: PlatformDuration = durationOfMinutes(30)

        actual val DEFAULT_REMOTE_DURATION_RANDOM_PERCENT: Int = 30

        actual val DEFAULT_LOCAL_CACHE_MAX_SIZE: Int = 100

        actual val DEFAULT_LOCAL_DURATION: PlatformDuration = durationOfMinutes(1)
    }
}
