package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import org.babyfish.jimmer.compat.PlatformDuration

interface CacheLocker {

    @Throws(Exception::class)
    fun locking(
        binder: LockableBinder<*, *>,
        missedKeys: Set<*>,
        waitingDuration: PlatformDuration?,
        lockingDuration: PlatformDuration,
        action: Action
    )

        fun interface Action {
        fun execute(locked: Boolean)
    }
}
