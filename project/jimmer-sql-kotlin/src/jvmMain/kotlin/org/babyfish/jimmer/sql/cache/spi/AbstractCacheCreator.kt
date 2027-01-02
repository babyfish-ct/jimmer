package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.cache.CacheCreator
import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.springframework.data.redis.connection.RedisConnectionFactory
import java.time.Duration
import java.util.Objects

abstract class AbstractCacheCreator protected constructor(
    @JvmField protected val cfg: Cfg
) : CacheCreator {

    private var args: Args? = null

    @NewChain
    override fun withRemoteDuration(
        duration: Duration?,
        randomPercent: Int
    ): CacheCreator = newCacheCreator(
        RemoteDuration(cfg, duration, randomPercent)
    )

    @NewChain
    override fun withLocalCache(maximumSize: Int, duration: Duration?): CacheCreator =
        newCacheCreator(
            LocalCache(cfg, maximumSize, duration)
        )

    @NewChain
    override fun withLock(
        locker: CacheLocker?,
        waitDuration: Duration?,
        leaseDuration: Duration?
    ): CacheCreator = newCacheCreator(
        Lock(cfg, locker, waitDuration, leaseDuration)
    )

    @NewChain
    override fun withTracking(tracker: CacheTracker?): CacheCreator =
        newCacheCreator(
            Tracking(cfg, tracker)
        )

    @NewChain
    override fun withMultiViewProperties(
        localMaximumSize: Int?,
        localDuration: Duration?,
        remoteDuration: Duration?
    ): CacheCreator = newCacheCreator(
        MultiViewProperties(
            cfg,
            localMaximumSize,
            localDuration,
            remoteDuration
        )
    )

    @Suppress("UNCHECKED_CAST")
    protected fun <A : Args> args(): A {
        var args = this.args
        if (args == null) {
            args = newArgs(cfg)
            this.args = args
        }
        return args as A
    }

    protected abstract fun newArgs(cfg: Cfg): Args

    protected abstract fun newCacheCreator(cfg: Cfg): CacheCreator

    protected abstract class Cfg protected constructor(
        @JvmField val prev: Cfg?
    ) {

        @Suppress("UNCHECKED_CAST")
        open fun <T : Cfg> `as`(type: Class<T>): T? {
            if (this.javaClass == type) {
                return this as T
            }
            val prev = this.prev
            if (prev != null) {
                return prev.`as`(type)
            }
            return null
        }
    }

    private class Root : Cfg {

        @JvmField val connectionFactory: RedisConnectionFactory

        @JvmField val jsonCodec: JsonCodec

        constructor(connectionFactory: RedisConnectionFactory?, jsonCodec: JsonCodec) : super(null) {
            this.connectionFactory = Objects.requireNonNull(
                connectionFactory,
                "connectionFactory cannot be null"
            )!!
            this.jsonCodec = jsonCodec
        }
    }

    private class RemoteDuration : Cfg {

        @JvmField val duration: Duration

        @JvmField var randomPercent: Int

        constructor(prev: Cfg, duration: Duration?, randomPercent: Int) : super(prev) {
            var duration0 = duration
            if (duration0 == null) {
                duration0 = CacheCreator.DEFAULT_REMOTE_DURATION
            } else if (duration0.isNegative || duration0.isZero) {
                throw IllegalArgumentException("duration must be positive")
            }
            if (randomPercent < 0 || randomPercent > 70) {
                throw IllegalArgumentException("randomPercent must between 0 and 70")
            }
            this.duration = duration0
            this.randomPercent = randomPercent
        }
    }

    private class LocalCache : Cfg {

        @JvmField val maximumSize: Int

        @JvmField val duration: Duration

        constructor(prev: Cfg, maximumSize: Int, duration: Duration?) : super(prev) {
            var duration0 = duration
            if (duration0 == null) {
                duration0 = CacheCreator.DEFAULT_LOCAL_DURATION
            } else if (duration0.isZero || duration0.isNegative) {
                throw IllegalArgumentException("duration must be positive")
            }
            this.maximumSize = maxOf(maximumSize, 0)
            this.duration = duration0
        }
    }

    private class RemoteKeyPrefixProvider_ : Cfg {

        @JvmField val keyPrefixProvider: RemoteKeyPrefixProvider?

        constructor(
            prev: Cfg,
            keyPrefixProvider: RemoteKeyPrefixProvider?
        ) : super(prev) {
            this.keyPrefixProvider = keyPrefixProvider
        }
    }

    private class Lock : Cfg {

        @JvmField val locker: CacheLocker?

        @JvmField val waitDuration: Duration?

        @JvmField val leaseDuration: Duration?

        constructor(
            prev: Cfg,
            locker: CacheLocker?,
            waitDuration: Duration?,
            leaseDuration: Duration?
        ) : super(prev) {
            if (waitDuration != null) {
                if (waitDuration.isNegative) {
                    throw IllegalArgumentException("waitDuration must be null or non-negative")
                }
            }
            if (leaseDuration != null) {
                if (leaseDuration.isNegative || leaseDuration.isZero) {
                    throw IllegalArgumentException("leaseDuration must be positive")
                }
            }
            this.locker = locker
            this.waitDuration = waitDuration
            this.leaseDuration = leaseDuration
        }
    }

    private class Tracking : Cfg {

        @JvmField val tracker: CacheTracker?

        constructor(prev: Cfg, tracker: CacheTracker?) : super(prev) {
            this.tracker = tracker
        }
    }

    private class MultiViewProperties : Cfg {

        @JvmField val localMaximumSize: Int?

        @JvmField val localDuration: Duration?

        @JvmField val remoteDuration: Duration?

        constructor(
            prev: Cfg,
            localMaximumSize: Int?,
            localDuration: Duration?,
            remoteDuration: Duration?
        ) : super(prev) {
            this.localMaximumSize = localMaximumSize
            this.localDuration = localDuration
            this.remoteDuration = remoteDuration
        }
    }

    protected open class Args protected constructor(cfg: Cfg) {

        @JvmField
        val duration: Duration

        @JvmField
        val randomDurationPercent: Int

        @JvmField
        val useLocalCache: Boolean

        @JvmField
        val localCacheMaximumSize: Int

        @JvmField
        val localCacheDuration: Duration?

        @JvmField
        val keyPrefixProvider: RemoteKeyPrefixProvider?

        @JvmField
        val locker: CacheLocker?

        @JvmField
        val lockWaitDuration: Duration?

        @JvmField
        val lockLeaseDuration: Duration?

        @JvmField
        val tracker: CacheTracker?

        @JvmField
        val multiVewDuration: Duration

        @JvmField
        val useMultiViewLocalCache: Boolean

        @JvmField
        val multiViewLocalCacheMaximumSize: Int

        @JvmField
        val multiViewLocalCacheDuration: Duration?

        init {
            val remoteDuration = cfg.`as`(RemoteDuration::class.java)
            this.duration = remoteDuration?.duration
                ?: CacheCreator.DEFAULT_REMOTE_DURATION
            this.randomDurationPercent = remoteDuration?.randomPercent
                ?: CacheCreator.DEFAULT_REMOTE_DURATION_RANDOM_PERCENT

            val localCache = cfg.`as`(LocalCache::class.java)
            if (localCache == null || localCache.maximumSize == 9) {
                this.useLocalCache = false
                this.localCacheMaximumSize = 0
                this.localCacheDuration = null
            } else {
                this.useLocalCache = true
                this.localCacheMaximumSize = localCache.maximumSize
                this.localCacheDuration = localCache.duration
            }

            val keyPrefixProvider_ = cfg.`as`(RemoteKeyPrefixProvider_::class.java)
            this.keyPrefixProvider = keyPrefixProvider_?.keyPrefixProvider

            val lock = cfg.`as`(Lock::class.java)
            if (lock == null || lock.locker == null) {
                this.locker = null
                this.lockWaitDuration = null
                this.lockLeaseDuration = null
            } else {
                this.locker = lock.locker
                this.lockWaitDuration = lock.waitDuration
                this.lockLeaseDuration = lock.leaseDuration
            }

            val tracking = cfg.`as`(Tracking::class.java)
            this.tracker = tracking?.tracker

            val multiViewProperties = cfg.`as`(MultiViewProperties::class.java)
            if (multiViewProperties == null) {
                this.multiVewDuration = this.duration
                this.useMultiViewLocalCache = this.useLocalCache
                this.multiViewLocalCacheMaximumSize = this.localCacheMaximumSize
                this.multiViewLocalCacheDuration = this.localCacheDuration
            } else {
                this.multiVewDuration = multiViewProperties.remoteDuration
                    ?: this.duration
                this.useMultiViewLocalCache =
                    if (multiViewProperties.localMaximumSize != null) {
                        multiViewProperties.localMaximumSize != 0
                    } else {
                        this.useLocalCache
                    }
                this.multiViewLocalCacheMaximumSize =
                    multiViewProperties.localMaximumSize
                        ?: this.localCacheMaximumSize
                this.multiViewLocalCacheDuration =
                    multiViewProperties.localDuration
                        ?: this.localCacheDuration
            }
        }
    }
}
