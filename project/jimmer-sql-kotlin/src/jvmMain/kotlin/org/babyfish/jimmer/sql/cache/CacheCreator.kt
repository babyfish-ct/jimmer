package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import java.time.Duration

interface CacheCreator {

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
    fun withRemoteDuration(duration: Duration?): CacheCreator =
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
    fun withRemoteDuration(duration: Duration?, randomPercent: Int): CacheCreator

    @NewChain
    fun withLocalCache(maxSize: Int): CacheCreator =
        withLocalCache(maxSize, DEFAULT_LOCAL_DURATION)

    @NewChain
    fun withLocalCache(duration: Duration?): CacheCreator =
        withLocalCache(DEFAULT_LOCAL_CACHE_MAX_SIZE, duration)

    @NewChain
    fun withLocalCache(maxSize: Int, duration: Duration?): CacheCreator

    @NewChain
    fun withoutLocalCache(): CacheCreator =
        withLocalCache(0, null)

    @NewChain
    fun withLock(
        locker: CacheLocker?,
        waitDuration: Duration?,
        leaseDuration: Duration?
    ): CacheCreator

    @NewChain
    fun withHardLock(
        locker: CacheLocker?,
        leaseDuration: Duration?
    ): CacheCreator =
        withLock(locker, null, leaseDuration)

    @NewChain
    fun withSoftLock(
        locker: CacheLocker?,
        leaseDuration: Duration?
    ): CacheCreator =
        withLock(locker, Duration.ZERO, leaseDuration)

    @NewChain
    fun withoutLock(): CacheCreator =
        withLock(null, null, null)

    @NewChain
    fun withTracking(tracker: CacheTracker?): CacheCreator

    @NewChain
    fun withoutTracking(): CacheCreator =
        withTracking(null)

    @NewChain
    fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: Duration?
    ): CacheCreator =
        withMultiViewProperties(localMaximumSize, localDuration, null)

    @NewChain
    fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: Duration?,
        remoteDuration: Duration?
    ): CacheCreator

    fun <K, V> createForObject(type: ImmutableType): Cache<K, V>

    fun <K, V> createForProp(prop: ImmutableProp, multiView: Boolean): Cache<K, V>

    companion object {

        @JvmField
        val DEFAULT_REMOTE_DURATION: Duration = Duration.ofMinutes(30)

        @JvmField
        val DEFAULT_REMOTE_DURATION_RANDOM_PERCENT: Int = 30

        @JvmField
        val DEFAULT_LOCAL_CACHE_MAX_SIZE: Int = 100

        @JvmField
        val DEFAULT_LOCAL_DURATION: Duration = Duration.ofMinutes(1)
    }
}
