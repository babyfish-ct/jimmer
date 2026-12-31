package org.babyfish.jimmer.sql

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.sql.cache.PropCacheInvalidator
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.loader.TransientResolverContext
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface TransientResolver<ID, V> : PropCacheInvalidator {
    fun resolve(ids: Collection<ID>): Map<ID, V>

    fun resolve(ids: Collection<ID>, ctx: TransientResolverContext): Map<ID, V> =
        resolve(ids)

    fun getDefaultValue(): V? = null

    fun getParameterMapRef(): Ref<PlatformSortedMap<String, Any>?>? = Ref.empty()

    companion object {
        fun currentConnection(): SqlConnection {
            val ctx = TransientResolverContext.peek()
                ?: throw IllegalStateException("The current thread is not resolving transient resolver")
            return ctx.connection
        }
    }
}
