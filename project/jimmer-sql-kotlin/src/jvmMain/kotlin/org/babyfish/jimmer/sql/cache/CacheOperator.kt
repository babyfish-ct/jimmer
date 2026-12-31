package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.JSqlClient

interface CacheOperator {

    fun initialize(sqlClient: JSqlClient?) {}

    fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?)

    fun deleteAll(
        cache: UsedCache<Any, *>,
        keys: Collection<@JvmSuppressWildcards Any?>,
        reason: Any?
    )

    companion object {

        @JvmStatic
        fun isSuspending(): Boolean =
            Suspending.LOCAL.get() != null

        @JvmStatic
        fun suspending(block: Runnable) {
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
