package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.cache.CacheLocker
import java.time.Duration

interface LockedBinder<K, V> {

    fun unwrap(): LockableBinder<K, V>

    fun locker(): CacheLocker

    fun waitDuration(): Duration?

    fun leaseDuration(): Duration?
}
