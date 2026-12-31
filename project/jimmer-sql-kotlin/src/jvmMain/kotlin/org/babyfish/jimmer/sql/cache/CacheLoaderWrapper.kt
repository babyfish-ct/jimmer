package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.runtime.Internal
import java.util.Collections
import java.util.HashMap

class CacheLoaderWrapper<K, V>(
    private val raw: CacheLoader<K, V>?,
    private val requiresNewDraftContext: Boolean
) : CacheLoader<K, V> {

    @Suppress("UNCHECKED_CAST")
    override fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> {
        if (keys.isEmpty()) {
            return Collections.emptyMap()
        }
        if (!requiresNewDraftContext) {
            return raw!!.loadAll(keys)
        }
        return Internal.requiresNewDraftContext { ctx ->
            val map = raw!!.loadAll(keys)
            val resolvedMap = HashMap<K, V>((map.size * 4 + 2) / 3)
            for (e in map.entries) {
                resolvedMap[e.key] = ctx.resolveObject(e.value) as V
            }
            resolvedMap
        }
    }

    companion object {

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <K, V> wrap(
            loader: CacheLoader<K, V>?,
            requiresNewDraftContext: Boolean
        ): CacheLoader<K, V>? {
            if (loader is CacheLoaderWrapper<*, *>) {
                return loader as CacheLoader<K, V>
            }
            return CacheLoaderWrapper(loader, requiresNewDraftContext)
        }
    }
}
