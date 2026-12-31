package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsNullable
import org.babyfish.jimmer.meta.immutablePropIsReferenceList
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.compat.PlatformObjects
import org.babyfish.jimmer.sql.compat.PlatformSupplier
import org.babyfish.jimmer.sql.compat.PlatformThreadLocal

open class UsedCacheImpl<K, V>
constructor(
    raw: Cache<K, V>?,
    private val operator: CacheOperator?
) : UsedCache<K, V> {

    protected val raw: Cache<K, V> =
        PlatformObjects.requireNonNull(raw, "raw cannot be null")

    override fun type(): ImmutableType = raw.type()

    override fun prop(): ImmutableProp? = raw.prop()

    override fun getAll(
        keys: Collection<K>,
        env: CacheEnvironment<K, V>
    ): Map<K, V> =
        loading(PlatformSupplier {
            val valueMap = raw.getAll(keys, env)
            for (value in valueMap.values) {
                validateResult(value)
            }
            valueMap
        })

    @Suppress("UNCHECKED_CAST")
    override fun delete(key: K) {
        if (operator == null || CacheOperator.isSuspending()) {
            raw.delete(key)
        } else {
            operator.delete(this as UsedCache<Any, *>, key, null)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun delete(key: K, reason: Any?) {
        if (operator == null || CacheOperator.isSuspending()) {
            raw.delete(key, reason)
        } else {
            operator.delete(this as UsedCache<Any, *>, key, reason)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun deleteAll(keys: Collection<K>) {
        if (keys.isEmpty()) {
            return
        }
        if (keys.size == 1) {
            delete(keys.iterator().next())
        } else if (operator == null || CacheOperator.isSuspending()) {
            raw.deleteAll(keys)
        } else {
            operator.deleteAll(this as UsedCache<Any, *>, keys as Collection<Any?>, null)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun deleteAll(
        keys: Collection<K>,
        reason: Any?
    ) {
        if (keys.isEmpty()) {
            return
        }
        if (keys.size == 1) {
            delete(keys.iterator().next(), reason)
        } else if (operator == null || CacheOperator.isSuspending()) {
            raw.deleteAll(keys, reason)
        } else {
            operator.deleteAll(this as UsedCache<Any, *>, keys as Collection<Any?>, reason)
        }
    }

    protected open fun <R> loading(block: PlatformSupplier<R>): R {
        val disabledCaches = LOADING_CACHES_LOCAL.get()
            ?: HashSet<UsedCache<*, *>>().also { LOADING_CACHES_LOCAL.set(it) }
        disabledCaches.add(this)
        try {
            return block.get()
        } finally {
            disabledCaches.remove(this)
            if (disabledCaches.isEmpty()) {
                LOADING_CACHES_LOCAL.remove()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    protected open fun validateResult(result: Any?) {
        val type = raw.type()
        val prop = raw.prop()
        if (result == null) {
            if (prop != null &&
                !immutablePropIsReferenceList(prop, TargetLevel.OBJECT) &&
                !immutablePropIsNullable(prop)
            ) {
                throw IllegalArgumentException(
                    "Property cache for \"" +
                        prop +
                        "\" must return non-null value"
                )
            }
        } else {
            if (prop == null) {
                if (result !is ImmutableSpi) {
                    throw IllegalArgumentException(
                        "Object cache for \"" +
                            type +
                            "\" must return object"
                    )
                }
                if (result is Draft) {
                    throw IllegalArgumentException(
                        "Object cache for \"" +
                            type +
                            "\" cannot return draft"
                    )
                }
            } else if (immutablePropIsReferenceList(prop, TargetLevel.OBJECT)) {
                if (result !is List<*>) {
                    throw IllegalArgumentException(
                        "Association id list cache for \"" +
                            prop +
                            "\" must return list"
                    )
                }
                val rows = result as List<Any?>
                for (row in rows) {
                    if (row is ImmutableSpi || row is List<*>) {
                        throw IllegalArgumentException(
                            "Association id list cache for \"" +
                                prop +
                                "\" returns a list " +
                                "but some elements are not simple id values"
                        )
                    }
                }
            } else if (result is ImmutableSpi || result is List<*>) {
                throw IllegalArgumentException(
                    "Property cache for \"" +
                        prop +
                        "\" must return simple value"
                )
            }
        }
    }

    override fun hashCode(): Int =
        PlatformObjects.hash(raw)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other::class != this::class) return false
        other as UsedCacheImpl<*, *>
        return raw == other.raw
    }

    override fun toString(): String =
        "CacheWrapper{raw=$raw}"

    companion object {

        private val LOADING_CACHES_LOCAL: PlatformThreadLocal<MutableSet<UsedCache<*, *>>> =
            PlatformThreadLocal()

        @Suppress("UNCHECKED_CAST")
        fun <K, V> wrap(
            cache: Cache<K, V>?,
            operator: CacheOperator?
        ): UsedCache<K, V>? {
            if (cache == null) {
                return null
            }
            var raw = cache
            if (raw is UsedCache<*, *>) {
                val wrapper = raw as UsedCacheImpl<K, V>
                if (wrapper.operator == operator) {
                    return wrapper
                }
                raw = wrapper.raw
            }
            if (raw is Cache.Parameterized<*, *>) {
                return ParameterizedUsedCacheImpl(
                    raw as Cache.Parameterized<K, V>,
                    operator
                )
            }
            return UsedCacheImpl(raw, operator)
        }

        fun <K, V> export(cache: UsedCache<K, V>?): UsedCache<K, V>? {
            if (cache != null) {
                val disabledCaches = LOADING_CACHES_LOCAL.get()
                if (disabledCaches != null && disabledCaches.contains(cache)) {
                    return null
                }
            }
            return cache
        }

        @Suppress("UNCHECKED_CAST")
        fun <K, V> unwrap(cache: Cache<K, V>?): Cache<K, V>? {
            if (cache is UsedCache<*, *>) {
                val wrapper = cache as UsedCacheImpl<K, V>
                return wrapper.raw
            }
            return cache
        }
    }
}
