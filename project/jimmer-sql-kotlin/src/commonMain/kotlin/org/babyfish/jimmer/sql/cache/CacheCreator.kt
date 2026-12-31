package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.compat.PlatformDuration
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

expect interface CacheCreator {

    open fun withRemoteDuration(duration: PlatformDuration?): CacheCreator

    fun withRemoteDuration(duration: PlatformDuration?, randomPercent: Int): CacheCreator

    open fun withLocalCache(maxSize: Int): CacheCreator

    open fun withLocalCache(duration: PlatformDuration?): CacheCreator

    fun withLocalCache(maxSize: Int, duration: PlatformDuration?): CacheCreator

    open fun withoutLocalCache(): CacheCreator

    fun withLock(
        locker: CacheLocker?,
        waitDuration: PlatformDuration?,
        leaseDuration: PlatformDuration?
    ): CacheCreator

    open fun withHardLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator

    open fun withSoftLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator

    open fun withoutLock(): CacheCreator

    fun withTracking(tracker: CacheTracker?): CacheCreator

    open fun withoutTracking(): CacheCreator

    open fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?
    ): CacheCreator

    fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?,
        remoteDuration: PlatformDuration?
    ): CacheCreator

    fun <K, V> createForObject(type: ImmutableType): Cache<K, V>

    fun <K, V> createForProp(prop: ImmutableProp, multiView: Boolean): Cache<K, V>

    companion object {
        val DEFAULT_REMOTE_DURATION: PlatformDuration

        val DEFAULT_REMOTE_DURATION_RANDOM_PERCENT: Int

        val DEFAULT_LOCAL_CACHE_MAX_SIZE: Int

        val DEFAULT_LOCAL_DURATION: PlatformDuration
    }
}
