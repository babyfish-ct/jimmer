package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLoader
import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.sql.exception.ExecutionException
import java.util.HashMap
import java.util.LinkedHashSet
import java.util.function.Supplier

open class ChainCacheImpl<K, V>(
    binders: List<@JvmSuppressWildcards Binder<K>>
) : Cache<K, V> {

    companion object {

        private val LOADER_LOCAL = ThreadLocal<CacheLoader<*, *>>()

        @JvmStatic
        protected fun <R> usingCacheLoading(
            loader: CacheLoader<*, *>?,
            block: Supplier<R>
        ): R {
            if (loader == null) {
                throw IllegalArgumentException("loader cannot be null")
            }
            val oldLoader = LOADER_LOCAL.get()
            LOADER_LOCAL.set(loader)
            try {
                return block.get()
            } finally {
                if (oldLoader != null) {
                    LOADER_LOCAL.set(oldLoader)
                } else {
                    LOADER_LOCAL.remove()
                }
            }
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        protected fun <K, V> currentCacheLoader(): CacheLoader<K, V> {
            val loader = LOADER_LOCAL.get()
            if (loader == null) {
                throw IllegalStateException(
                    "Cache binder can only be called by chain cache"
                )
            }
            return loader as CacheLoader<K, V>
        }
    }

    @JvmField
    protected val type: ImmutableType?

    @JvmField
    protected val prop: ImmutableProp?

    @JvmField
    protected val node: Node<K, V>

    init {
        if (binders.isEmpty()) {
            throw IllegalArgumentException("binders cannot be empty")
        }
        var cacheType: ImmutableType? = null
        var cacheProp: ImmutableProp? = null
        var node: Node<K, V> = createTailNode()
        val itr = binders.listIterator(binders.size)
        while (itr.hasPrevious()) {
            val binder = itr.previous()
            val binderType = binder.type()
            val binderProp = binder.prop()
            if (cacheType == null) {
                cacheType = binderType
                cacheProp = binderProp
            } else {
                if (cacheType !== binderType || cacheProp !== binderProp) {
                    throw IllegalArgumentException(
                        "Not all binders belong to same type/prop"
                    )
                }
            }
            node = createNode(binder, node)
        }
        this.type = cacheType
        this.prop = cacheProp
        this.node = node
    }

    override fun type(): ImmutableType = this.type ?: nullValue()

    override fun prop(): ImmutableProp? = prop

    override fun getAll(
        keys: Collection<@JvmSuppressWildcards K>,
        env: CacheEnvironment<K, V>
    ): Map<K, V> =
        usingCacheLoading(env.loader) { node.loadAll(keys) }

    override fun deleteAll(
        keys: Collection<@JvmSuppressWildcards K>,
        reason: Any?
    ) {
        node.deleteAll(keys, reason)
    }

    @Suppress("UNCHECKED_CAST")
    protected open fun createNode(binder: Any?, next: Node<K, V>): Node<K, V> {
        if (binder is LoadingBinder<*, *>) {
            return LoadingNode(binder as LoadingBinder<K, V>, next)
        }
        return SimpleNode.create(binder as SimpleBinder<K, V>, next)
    }

    protected open fun createTailNode(): TailNode<K, V> = TailNode()

    protected interface Node<K, V> : CacheChain<K, V> {
        fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)
    }

    private class LoadingNode<K, V>(
        private val binder: LoadingBinder<K, V>,
        private val next: Node<K, V>
    ) : Node<K, V> {

        init {
            binder.initialize(next)
        }

        override fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            binder.getAll(keys)

        override fun deleteAll(
            keys: Collection<@JvmSuppressWildcards K>,
            reason: Any?
        ) {
            next.deleteAll(keys, reason)
            binder.deleteAll(keys, reason)
        }
    }

    protected open class SimpleNode<K, V> protected constructor(
        @JvmField protected val binder: SimpleBinder<K, V>,
        @JvmField protected val next: Node<K, V>
    ) : Node<K, V> {

        override fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> {
            val map = binder.getAll(keys)
            if (map.size < keys.size) {
                if (binder is LockedBinder<*, *>) {
                    val lockedBinder = binder as LockedBinder<*, *>
                    val missedKeys = missedKeys(keys, map)
                    try {
                        lockedBinder.locker().locking(
                            lockedBinder.unwrap(),
                            missedKeys,
                            lockedBinder.waitDuration(),
                            lockedBinder.leaseDuration()!!,
                            object : CacheLocker.Action {
                                override fun execute(locked: Boolean) {
                                    loadAllForNext(missedKeys, map as MutableMap<K, V>, locked)
                                }
                            }
                        )
                    } catch (ex: ExecutionException) {
                        throw ex
                    } catch (ex: Exception) {
                        throw ExecutionException(
                            "Failed to load missed data and update cache",
                            ex
                        )
                    }
                } else {
                    loadAllForNext(missedKeys(keys, map), map as MutableMap<K, V>, true)
                }
            }
            return map
        }

        override fun deleteAll(
            keys: Collection<@JvmSuppressWildcards K>,
            reason: Any?
        ) {
            if (keys.isEmpty()) {
                return
            }
            if (binder is LockedBinder<*, *>) {
                val lockedBinder = binder as LockedBinder<*, *>
                try {
                    lockedBinder.locker().locking(
                        lockedBinder.unwrap(),
                        if (keys is Set<*>) keys else LinkedHashSet(keys),
                        null,
                        lockedBinder.leaseDuration()!!,
                        object : CacheLocker.Action {
                            override fun execute(locked: Boolean) {
                                next.deleteAll(keys, reason)
                                binder.deleteAll(keys, reason)
                            }
                        }
                    )
                } catch (ex: ExecutionException) {
                    throw ex
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "Failed to delete keys from cache",
                        ex
                    )
                }
            } else {
                next.deleteAll(keys, reason)
                binder.deleteAll(keys, reason)
            }
        }

        private fun loadAllForNext(
            missedKeys: Collection<K>,
            loadedMap: MutableMap<K, V>,
            updateBinder: Boolean
        ) {
            var mapFromNext = next.loadAll(missedKeys)
            if (mapFromNext.size < missedKeys.size) {
                val copy = HashMap(mapFromNext)
                if (updateBinder) {
                    for (missedKey in missedKeys) {
                        if (!copy.containsKey(missedKey)) {
                            copy[missedKey] = nullValue()
                        }
                    }
                }
                mapFromNext = copy
            }
            if (updateBinder) {
                binder.setAll(mapFromNext)
            }
            loadedMap.putAll(mapFromNext)
        }

        companion object {
            @JvmSynthetic
            fun <K, V> create(
                binder: SimpleBinder<K, V>,
                next: Node<K, V>
            ): SimpleNode<K, V> = SimpleNode(binder, next)
        }
    }

    protected open class TailNode<K, V> : Node<K, V> {

        override fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> {
            val loader = ChainCacheImpl.currentCacheLoader<K, V>()
            return loader.loadAll(keys)
        }

        override fun deleteAll(
            keys: Collection<@JvmSuppressWildcards K>,
            reason: Any?
        ) {
        }
    }
}

private fun <K, V> missedKeys(keys: Collection<K>, loadedMap: Map<K, V>): Set<K> {
    val missedKeys = LinkedHashSet<K>()
    for (key in keys) {
        if (!loadedMap.containsKey(key)) {
            missedKeys.add(key)
        }
    }
    return missedKeys
}

@Suppress("UNCHECKED_CAST")
private fun <T> nullValue(): T = null as T
