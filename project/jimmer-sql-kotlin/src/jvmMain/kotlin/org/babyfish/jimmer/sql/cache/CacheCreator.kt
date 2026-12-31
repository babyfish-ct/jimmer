package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.compat.PlatformDuration
import org.babyfish.jimmer.compat.durationOfMinutes
import org.babyfish.jimmer.compat.zeroDuration
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

actual interface CacheCreator {

    /**
     * Set L2 cache expiration time.
     *
     * <p>This method does not modify the current object, but creates a new object.</p>
     *
     * <p>Note: This method is equivalent to {@code withRemoteDuration(duration, 30)}</p>
     *
     * @param duration The expiration time
     * @return The created new object
     */
    @NewChain
    actual open fun withRemoteDuration(duration: PlatformDuration?): CacheCreator =
        withRemoteDuration(duration, DEFAULT_REMOTE_DURATION_RANDOM_PERCENT)

    /**
     * Set L2 cache expiration time.
     *
     * <p>This method does not modify the current object, but creates a new object.</p>
     *
     * @param duration The expiration time
     * @param randomPercent A random percent
     *     <p>Batch loading is a frequently used optimization method in jimmer,
     *     so a batch of values are often put into the cache at the same time.
     *     If the expiration time of these cached data is the same,
     *     then in the future, some affected data will be discarded by the cache
     *     at the same time so that a big hole will appear in the defense of the cache,
     *     which is easy to be penetrated.</p>
     *
     *     <p>To solve this problem, Jimmer supports a random factor that modifies
     *     the expiration time and then applies it to the L2 cache,
     *     ultimately making the expiration time of the data uneven.</p>
     * @return The created new object
     */
    @NewChain
    actual fun withRemoteDuration(duration: PlatformDuration?, randomPercent: Int): CacheCreator

    @NewChain
    actual open fun withLocalCache(maxSize: Int): CacheCreator =
        withLocalCache(maxSize, DEFAULT_LOCAL_DURATION)

    @NewChain
    actual open fun withLocalCache(duration: PlatformDuration?): CacheCreator =
        withLocalCache(DEFAULT_LOCAL_CACHE_MAX_SIZE, duration)

    @NewChain
    actual fun withLocalCache(maxSize: Int, duration: PlatformDuration?): CacheCreator

    @NewChain
    actual open fun withoutLocalCache(): CacheCreator =
        withLocalCache(0, null)

    @NewChain
    actual fun withLock(
        locker: CacheLocker?,
        waitDuration: PlatformDuration?,
        leaseDuration: PlatformDuration?
    ): CacheCreator

    @NewChain
    actual open fun withHardLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator =
        withLock(locker, null, leaseDuration)

    @NewChain
    actual open fun withSoftLock(
        locker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): CacheCreator =
        withLock(locker, zeroDuration(), leaseDuration)

    @NewChain
    actual open fun withoutLock(): CacheCreator =
        withLock(null, null, null)

    @NewChain
    actual fun withTracking(tracker: CacheTracker?): CacheCreator

    @NewChain
    actual open fun withoutTracking(): CacheCreator =
        withTracking(null)

    @NewChain
    actual open fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?
    ): CacheCreator =
        withMultiViewProperties(localMaximumSize, localDuration, null)

    @NewChain
    actual fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: PlatformDuration?,
        remoteDuration: PlatformDuration?
    ): CacheCreator

    actual fun <K, V> createForObject(type: ImmutableType): Cache<K, V>

    actual fun <K, V> createForProp(prop: ImmutableProp, multiView: Boolean): Cache<K, V>

    actual companion object {

        @JvmField
        actual val DEFAULT_REMOTE_DURATION: PlatformDuration = durationOfMinutes(30)

        @JvmField
        actual val DEFAULT_REMOTE_DURATION_RANDOM_PERCENT: Int = 30

        @JvmField
        actual val DEFAULT_LOCAL_CACHE_MAX_SIZE: Int = 100

        @JvmField
        actual val DEFAULT_LOCAL_DURATION: PlatformDuration = durationOfMinutes(1)
    }
}
