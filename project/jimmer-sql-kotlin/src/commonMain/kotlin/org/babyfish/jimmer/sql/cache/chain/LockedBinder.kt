package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.compat.PlatformDuration

interface LockedBinder<K, V> {

    fun unwrap(): LockableBinder<K, V>

    fun locker(): CacheLocker

    fun waitDuration(): PlatformDuration?

    fun leaseDuration(): PlatformDuration?
}
