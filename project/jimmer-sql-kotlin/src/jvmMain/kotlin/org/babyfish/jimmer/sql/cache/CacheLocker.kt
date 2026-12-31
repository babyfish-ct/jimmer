package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import java.time.Duration

interface CacheLocker {

    @Throws(Exception::class)
    fun locking(
        binder: LockableBinder<*, *>,
        missedKeys: Set<*>,
        waitingDuration: Duration?,
        lockingDuration: Duration,
        action: Action
    )

    @FunctionalInterface
    fun interface Action {
        fun execute(locked: Boolean)
    }
}
