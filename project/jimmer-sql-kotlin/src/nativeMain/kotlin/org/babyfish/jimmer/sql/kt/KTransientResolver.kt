package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.sql.loader.TransientResolverContext
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface KTransientResolver<ID : Any, V> : TransientResolver<ID, V> {

    override fun resolve(ids: Collection<ID>): Map<ID, V>

    fun resolve(ids: Collection<ID>, ctx: KTransientResolverContext): Map<ID, V> =
        resolve(ids)

    override fun resolve(ids: Collection<ID>, ctx: TransientResolverContext): Map<ID, V> =
        resolve(ids, KTransientResolverContext(ctx))

    override fun getDefaultValue(): V? = null

    override fun getParameterMapRef(): Ref<PlatformSortedMap<String, Any>?>? = Ref.empty()

    companion object {
        val currentConnection: SqlConnection
            get() = TransientResolver.currentConnection()
    }
}

class KTransientResolverContext internal constructor(
    private val javaContext: TransientResolverContext,
) {
    val connection: SqlConnection
        get() = javaContext.connection

    val prop: ImmutableProp
        get() = javaContext.prop

    val resolver: TransientResolver<*, *>
        get() = javaContext.resolver

    val sourceIds: Set<Any>
        get() = javaContext.sourceIds
}
