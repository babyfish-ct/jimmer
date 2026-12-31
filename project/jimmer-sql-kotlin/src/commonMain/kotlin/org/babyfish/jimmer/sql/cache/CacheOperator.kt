package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.compat.PlatformRunnable

expect interface CacheOperator {

    open fun initialize(sqlClient: SqlClient?)

    fun delete(cache: UsedCache<Any, *>, key: Any?, reason: Any?)

    fun deleteAll(
        cache: UsedCache<Any, *>,
        keys: Collection<Any?>,
        reason: Any?
    )

    companion object {
        fun isSuspending(): Boolean
        fun suspending(block: PlatformRunnable)
    }
}
