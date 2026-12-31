package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.compat.PlatformDuration
import org.babyfish.jimmer.compat.zeroDuration

interface LockableBinder<K, V> : SimpleBinder<K, V> {

    fun keyPrefix(): String

    fun hardLock(
        cacheLocker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): SimpleBinder<K, V> = lock(cacheLocker, null, leaseDuration)

    fun softLock(
        cacheLocker: CacheLocker?,
        leaseDuration: PlatformDuration?
    ): SimpleBinder<K, V> = lock(cacheLocker, zeroDuration(), leaseDuration)

    fun lock(
        cacheLocker: CacheLocker?,
        waitDuration: PlatformDuration?,
        leaseDuration: PlatformDuration?
    ): SimpleBinder<K, V> {
        if (cacheLocker == null) {
            return this
        }
        if (this is LockableBinder.Parameterized<*, *>) {
            return ParameterizedLockedSimpleBinder(
                this as LockableBinder.Parameterized<K, V>,
                cacheLocker,
                waitDuration,
                leaseDuration
            )
        }
        return LockedSimpleBinder(
            this,
            cacheLocker,
            waitDuration,
            leaseDuration
        )
    }

    interface Parameterized<K, V> : LockableBinder<K, V>, SimpleBinder.Parameterized<K, V> {

        override fun hardLock(
            cacheLocker: CacheLocker?,
            leaseDuration: PlatformDuration?
        ): SimpleBinder.Parameterized<K, V> = lock(cacheLocker, zeroDuration(), leaseDuration)

        override fun softLock(
            cacheLocker: CacheLocker?,
            leaseDuration: PlatformDuration?
        ): SimpleBinder<K, V> = lock(cacheLocker, zeroDuration(), leaseDuration)

        override fun lock(
            cacheLocker: CacheLocker?,
            waitDuration: PlatformDuration?,
            leaseDuration: PlatformDuration?
        ): SimpleBinder.Parameterized<K, V> {
            if (cacheLocker == null) {
                return this
            }
            return ParameterizedLockedSimpleBinder(
                this,
                cacheLocker,
                waitDuration,
                leaseDuration
            )
        }
    }
}
