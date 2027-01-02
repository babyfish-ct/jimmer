package org.babyfish.jimmer.sql.cache.redisson

import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import org.redisson.api.RLock
import org.redisson.api.RedissonClient
import java.time.Duration
import java.util.Objects
import java.util.TreeSet
import java.util.concurrent.TimeUnit

open class RedissonCacheLocker : CacheLocker {

    private val redissonClient: RedissonClient

    private val lockUpgradeThreshold: Int

    constructor(redissonClient: RedissonClient?) : this(redissonClient, 64)

    constructor(redissonClient: RedissonClient?, lockUpgradeThreshold: Int) {
        if (lockUpgradeThreshold < 2) {
            throw IllegalArgumentException("lockUpgradeThreshold cannot be less than 2")
        }
        this.redissonClient = Objects.requireNonNull(
            redissonClient,
            "redissonClient cannot be null"
        )!!
        this.lockUpgradeThreshold = lockUpgradeThreshold
    }

    @Throws(InterruptedException::class)
    override fun locking(
        binder: LockableBinder<*, *>,
        missedKeys: Set<*>,
        waitingDuration: Duration?,
        lockingDuration: Duration,
        action: CacheLocker.Action
    ) {
        var lockPrefix = "\$lock\$" + binder.keyPrefix()
        val lock: RLock
        if (missedKeys.size >= lockUpgradeThreshold) {
            // Too many small locks, merged into one big lock
            lock = redissonClient.getLock(lockPrefix)
        } else {
            lockPrefix += '-'
            // Sorted lock names can reduce the probability of dead lock
            val lockNames = TreeSet<String>()
            for (missedKey in missedKeys) {
                lockNames.add(lockPrefix + missedKey)
            }
            val locks = lockNames.map { redissonClient.getLock(it) }.toTypedArray()
            lock = redissonClient.getMultiLock(*locks)
        }
        if (waitingDuration == null) { // hard lock
            lock.lockInterruptibly(lockingDuration.toMillis(), TimeUnit.MILLISECONDS)
            try {
                action.execute(true)
            } finally {
                lock.unlock()
            }
        } else { // soft lock
            if (lock.tryLock(
                    waitingDuration.toMillis(),
                    lockingDuration.toMillis(),
                    TimeUnit.MILLISECONDS
                )
            ) {
                try {
                    action.execute(true)
                } finally {
                    lock.unlock()
                }
            } else {
                action.execute(false)
            }
        }
    }
}
