package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.sql.meta.MetadataStrategy
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Function

/*
 * Often there is only ONE key,
 * so create the ConcurrentHashMap only when a secondary key is used.
 */
open class MetaCache<T>(
    private val creator: Function<MetadataStrategy, T>,
    private val maxCount: Int
) {

    constructor(creator: Function<MetadataStrategy, T>) : this(creator, -1)

    @Volatile
    private var primaryKey: MetadataStrategy? = null

    private var primaryValue: T? = null

    @Volatile
    private var secondaryMap: ConcurrentHashMap<MetadataStrategy, T>? = null

    open fun get(strategy: MetadataStrategy): T {
        val primaryKey = this.primaryKey
        if (primaryKey != null) {
            if (strategy == primaryKey) {
                @Suppress("UNCHECKED_CAST")
                return primaryValue as T
            }
            val secondaryMap = this.secondaryMap
            if (secondaryMap != null) {
                val value = secondaryMap[strategy]
                if (value != null) {
                    return value
                }
            }
        }
        return getSlow(strategy)
    }

    @Synchronized
    private fun getSlow(strategy: MetadataStrategy): T {
        val primaryKey = this.primaryKey
        if (primaryKey == null) {
            val value = createValue(strategy)
            // Publish the value before the volatile key. A reader that sees
            // the key is therefore guaranteed to see the value as well.
            primaryValue = value
            this.primaryKey = strategy
            return value
        }
        if (strategy == primaryKey) {
            @Suppress("UNCHECKED_CAST")
            return primaryValue as T
        }
        val currentMap = this.secondaryMap
        if (currentMap != null) {
            val value = currentMap[strategy]
            if (value != null) {
                return value
            }
        }
        val secondaryMap = currentMap ?: ConcurrentHashMap<MetadataStrategy, T>().also {
            this.secondaryMap = it
        }
        if (maxCount != -1 && secondaryMap.size >= maxCount) {
            throw IllegalStateException(
                "Too many root sql clients are created, is it a bug?"
            )
        }
        val value = createValue(strategy)
        secondaryMap[strategy] = value
        return value
    }

    private fun createValue(strategy: MetadataStrategy): T {
        val value = creator.apply(strategy)
        if (value == null) {
            throw AssertionError("Internal bug: creator of MetaCache cannot return null")
        }
        return value
    }
}
