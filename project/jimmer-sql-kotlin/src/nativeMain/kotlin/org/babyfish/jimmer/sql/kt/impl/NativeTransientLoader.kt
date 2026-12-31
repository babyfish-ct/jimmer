package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.TypedTransientResolver
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.loader.TransientResolverContext
import org.babyfish.jimmer.sql.runtime.SqlConnection

internal object NativeTransientLoader {

    @Suppress("UNCHECKED_CAST")
    fun process(
        runtime: NativeRuntime,
        con: SqlConnection?,
        plan: NativeEntityPlan,
        results: List<Any?>
    ): List<Any?> {
        if (plan.transientFields.isEmpty() || results.isEmpty()) return results
        val type = plan.type
        val idProp = type.idProp
        var current = results
        for (prop in plan.transientFields) {
            val resolver = runtime.transientResolver(prop) ?: continue
            val ids = current.mapNotNull { entity ->
                val spi = entity as? ImmutableSpi ?: return@mapNotNull null
                if (spi.__isLoaded(idProp.id)) spi.__get(idProp.id) else null
            }.distinct()
            if (ids.isEmpty()) continue
            val values = resolveWithCache(runtime, con, prop, resolver, ids, current)
            current = current.map { entity ->
                val spi = entity as? ImmutableSpi ?: return@map entity
                val id = if (spi.__isLoaded(idProp.id)) spi.__get(idProp.id) else null
                val hasValue = values.containsKey(id)
                val value: Any? = if (hasValue) values[id] else resolver.getDefaultValue()
                if (!hasValue && value == null && !prop.isNullable) {
                    return@map entity
                }
                Internal.produce(
                    type,
                    entity,
                    true,
                    DraftConsumer<Any> { draft ->
                        val draftSpi = draft as DraftSpi
                        if (value != null || prop.isNullable) {
                            draftSpi.__set(prop.id, value)
                        }
                        draftSpi.__show(prop.id, true)
                    }
                )
            }
        }
        return current
    }

    private fun resolveWithCache(
        runtime: NativeRuntime,
        con: SqlConnection?,
        prop: ImmutableProp,
        resolver: TransientResolver<*, *>,
        ids: List<Any>,
        entities: List<Any?>
    ): Map<Any?, Any?> {
        val client = runtime.ksqlClient as? NativeKSqlClientImpl
        val cache = client?.caches?.getPropertyCache<Any, Any?>(prop)
        if (client == null || cache == null) {
            return resolve(runtime, con, prop, resolver, ids, entities)
        }
        fun withConnection(connection: SqlConnection): Map<Any?, Any?> {
            val loader = CacheLoader<Any, Any?> { keys ->
                @Suppress("UNCHECKED_CAST")
                resolve(runtime, connection, prop, resolver, keys.toList(), null) as Map<Any, Any?>
            }
            val env = CacheEnvironment<Any, Any?>(
                client.javaClient,
                connection,
                loader,
                false
            )
            @Suppress("UNCHECKED_CAST")
            return cache.getAll(ids, env) as Map<Any?, Any?>
        }
        return if (con != null) {
            withConnection(con)
        } else {
            runtime.useConnection(null) { db ->
                withConnection(db)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun resolve(
        runtime: NativeRuntime,
        con: SqlConnection?,
        prop: ImmutableProp,
        resolver: TransientResolver<*, *>,
        ids: List<Any>,
        entities: List<Any?>?
    ): Map<Any?, Any?> {
        fun execute(connection: SqlConnection): Map<Any?, Any?> {
            val ctx = TransientResolverContext.push(connection, prop, resolver, ids)
            try {
                val typed = resolver as? TypedTransientResolver<*, *, *>
                return if (typed != null && entities != null) {
                    val content = entities.filterIsInstance<Any>()
                    val context = object : TypedTransientResolver.Context<Any> {
                        override val content: Collection<Any> = content
                        override val prop: ImmutableProp = prop
                    }
                    (typed as TypedTransientResolver<Any, Any, Any>)
                        .resolve(ids, context) as Map<Any?, Any?>
                } else {
                    (resolver as TransientResolver<Any, Any>)
                        .resolve(ids, ctx) as Map<Any?, Any?>
                }
            } finally {
                TransientResolverContext.pop(ctx)
            }
        }
        return if (con != null) {
            execute(con)
        } else {
            runtime.useConnection(null) { db ->
                execute(db)
            }
        }
    }
}
