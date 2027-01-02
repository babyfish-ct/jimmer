package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.compat.PlatformRunnable

actual interface CacheOperator {

    actual open fun initialize(sqlClient: SqlClient?) {}

    actual fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?)

    actual fun deleteAll(
        cache: UsedCache<Any, *>,
        keys: Collection<Any?>,
        reason: Any?
    )

    actual companion object {

        private var suspending: Boolean = false

        actual fun isSuspending(): Boolean = suspending

        actual fun suspending(block: PlatformRunnable) {
            if (suspending) {
                block.run()
            } else {
                suspending = true
                try {
                    block.run()
                } finally {
                    suspending = false
                }
            }
        }
    }
}
