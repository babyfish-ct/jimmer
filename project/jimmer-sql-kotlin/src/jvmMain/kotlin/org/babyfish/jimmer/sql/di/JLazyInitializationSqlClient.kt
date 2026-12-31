package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

abstract class JLazyInitializationSqlClient : AbstractJSqlClientDelegate() {

    @Volatile
    private var _sqlClient: JSqlClientImplementor? = null

    protected final override fun sqlClient(): JSqlClientImplementor {
        val existing = this._sqlClient
        if (existing == null) {
            return initialize()
        }
        return existing
    }

    @Synchronized
    private fun initialize(): JSqlClientImplementor {
        val existing = this._sqlClient
        if (existing != null) {
            return existing
        }
        val builder = createBuilder()
        val created = builder.build() as JSqlClientImplementor
        afterCreate(created)
        this._sqlClient = created
        return created
    }

    protected abstract fun createBuilder(): JSqlClient.Builder

    protected open fun afterCreate(sqlClient: JSqlClientImplementor) {
    }

    open fun unwrap(): JSqlClientImplementor {
        return sqlClient()
    }

    companion object {

        @JvmStatic
        fun newBuilder(): JSqlClient.Builder {
            return JSqlClient.newBuilder()
        }
    }
}
