package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.runtime.SqlConnection
import java.util.Collections

@FunctionalInterface
actual fun interface CacheLoader<K, V> {

    actual fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V>

    actual companion object {

        @JvmStatic
        fun <K, V> objectLoader(
            sqlClient: JSqlClient,
            con: SqlConnection,
            entityType: PlatformClass<V>
        ): CacheLoader<K, V> =
            CacheLoader { keys ->
                sqlClient.entities
                    .forConnection(con)
                    .findMapByIds(ObjectCacheFetchers.of(entityType), keys)
            }
    }
}

class ObjectCacheFetchers {

    companion object {

        private val CACHE: ClassCache<Fetcher<*>> =
            ClassCache { create(it) }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <V> of(type: PlatformClass<V>): Fetcher<V> =
            CACHE.get(type) as Fetcher<V>

        private fun create(type: PlatformClass<*>): Fetcher<*> =
            create(ImmutableType.get(type), Collections.emptySet())

        @Suppress("UNCHECKED_CAST")
        private fun create(immutableType: ImmutableType, inheritedPropNames: Set<String>): Fetcher<*> {
            var fetcher: Fetcher<*> = FetcherImpl(immutableType.javaClass as PlatformClass<Any>)
            for (prop in immutableType.objectCacheProps.values) {
                if (inheritedPropNames.contains(prop.name)) {
                    continue
                }
                val idViewProp = prop.idViewProp
                val fetchedProp = idViewProp ?: prop
                fetcher = if (prop.isReference(TargetLevel.PERSISTENT)) {
                    fetcher.add(fetchedProp.name, IdOnlyFetchType.RAW)
                } else {
                    fetcher.add(fetchedProp.name)
                }
            }
            val propNames = HashSet(inheritedPropNames)
            propNames.addAll(immutableType.objectCacheProps.keys)
            val derivedTypes = ArrayList(immutableType.directDerivedTypes)
            derivedTypes.sortWith(compareBy { it.javaClass.name })
            for (derivedType in derivedTypes) {
                fetcher = (fetcher as FetcherImplementor<*>).__forType(
                    create(derivedType, propNames)
                )
            }
            return fetcher
        }
    }
}
