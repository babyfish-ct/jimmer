package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.compat.PlatformRunnable

actual interface CacheOperator {

    actual open fun initialize(sqlClient: JSqlClient?) {}

    actual fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?)

    actual fun deleteAll(
        cache: UsedCache<Any, *>,
        keys: Collection<@JvmSuppressWildcards Any?>,
        reason: Any?
    )

    actual companion object {

        @JvmStatic
        actual fun isSuspending(): Boolean =
            Suspending.LOCAL.get() != null

        @JvmStatic
        actual fun suspending(block: PlatformRunnable) {
            if (Suspending.LOCAL.get() != null) {
                block.run()
            } else {
                Suspending.LOCAL.set(Suspending.INSTANCE)
                try {
                    block.run()
                } finally {
                    Suspending.LOCAL.remove()
                }
            }
        }
    }
}

private class Suspending private constructor() {

    companion object {

        @JvmField
        val LOCAL: ThreadLocal<Suspending> = ThreadLocal()

        @JvmField
        val INSTANCE: Suspending = Suspending()
    }
}
