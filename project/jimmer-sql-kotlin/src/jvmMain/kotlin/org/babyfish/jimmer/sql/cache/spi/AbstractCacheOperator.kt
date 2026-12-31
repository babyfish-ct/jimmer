package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.cache.CacheOperator
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

abstract class AbstractCacheOperator : CacheOperator {

    private var sqlClient: JSqlClientImplementor? = null

    final override fun initialize(sqlClient: JSqlClient?) {
        if (sqlClient == null) {
            throw IllegalArgumentException("The argument `sqlClient` cannot be null")
        }
        if (this.sqlClient != null && this.sqlClient !== sqlClient) {
            throw IllegalStateException(
                "The current cache operator has already be initialized, " +
                    "it cannot be shared by multiple sql clients"
            )
        }
        val implementor = sqlClient as JSqlClientImplementor
        onInitialize(implementor)
        this.sqlClient = implementor
    }

    protected fun sqlClient(): JSqlClientImplementor {
        val implementor = sqlClient
            ?: throw IllegalStateException("The current cache operator has not been initialized")
        return implementor
    }

    protected open fun onInitialize(sqlClient: JSqlClientImplementor) {}
}
