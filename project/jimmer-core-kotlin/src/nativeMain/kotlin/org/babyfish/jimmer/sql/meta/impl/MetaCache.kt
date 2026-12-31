package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.compat.PlatformFunction
import org.babyfish.jimmer.sql.meta.MetadataStrategy

/**
 * Native metadata strategy cache. Native targets execute single-threaded in
 * this layer, so the simple map preserves the same strategy-to-value mapping.
 */
open class MetaCache<T>(
    private val creator: PlatformFunction<MetadataStrategy, T>,
    private val maxCount: Int
) {

    constructor(creator: PlatformFunction<MetadataStrategy, T>) : this(creator, -1)

    private val map = mutableMapOf<MetadataStrategy, T>()

    open fun get(strategy: MetadataStrategy): T {
        val existing = map[strategy]
        if (existing != null) {
            return existing
        }
        if (maxCount != -1 && map.size >= maxCount) {
            throw IllegalStateException(
                "Too many root sql clients are created, is it a bug?"
            )
        }
        val value = creator.apply(strategy)
            ?: throw AssertionError("Internal bug: creator of MetaCache cannot return null")
        map[strategy] = value
        return value
    }
}
