package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheEnvironment
import org.babyfish.jimmer.sql.cache.CacheLocker
import org.babyfish.jimmer.sql.exception.ExecutionException
import java.util.HashMap
import java.util.LinkedHashSet
import java.util.SortedMap

open class ParameterizedChainCacheImpl<K, V>(
    binders: List<@JvmSuppressWildcards Binder<K>>
) : ChainCacheImpl<K, V>(binders), Cache.Parameterized<K, V> {

    init {
        var hasParameterizedBinder = false
        for (binder in binders) {
            val isParameterizedBinder =
                binder is LoadingBinder.Parameterized<*, *> ||
                    binder is SimpleBinder.Parameterized<*, *>
            if (hasParameterizedBinder && !isParameterizedBinder) {
                throw IllegalArgumentException(
                    "Parameterized binder must be after other binders"
                )
            }
            hasParameterizedBinder = isParameterizedBinder
        }
        if (!hasParameterizedBinder) {
            throw IllegalArgumentException("No parameterized binders")
        }
    }

    override fun getAll(
        keys: Collection<@JvmSuppressWildcards K>,
        parameterMap: SortedMap<String, Any>,
        env: CacheEnvironment<K, V>
    ): Map<K, V> =
        ChainCacheImpl.usingCacheLoading(
            env.loader,
            { (node as ParameterizedNode<K, V>).loadAll(keys, parameterMap) }
        )

    @Suppress("UNCHECKED_CAST")
    override fun createNode(binder: Any?, next: ChainCacheImpl.Node<K, V>): ChainCacheImpl.Node<K, V> {
        if (binder is LoadingBinder.Parameterized<*, *>) {
            return ParameterizedLoadingNode(
                binder as LoadingBinder.Parameterized<K, V>,
                next as ParameterizedNode<K, V>
            )
        }
        if (binder is SimpleBinder.Parameterized<*, *>) {
            return ParameterizedSimpleNode.create(
                binder as SimpleBinder.Parameterized<K, V>,
                next
            )
        }
        return super.createNode(binder, next)
    }

    override fun createTailNode(): TailNode<K, V> = TailNode()

    protected interface ParameterizedNode<K, V> : ChainCacheImpl.Node<K, V>, CacheChain.Parameterized<K, V>

    protected class TailNode<K, V> : ChainCacheImpl.TailNode<K, V>(), ParameterizedNode<K, V> {

        override fun loadAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V> {
            val loader = ChainCacheImpl.currentCacheLoader<K, V>()
            return loader.loadAll(keys)
        }
    }

    private class ParameterizedLoadingNode<K, V>(
        private val binder: LoadingBinder.Parameterized<K, V>,
        private val next: ParameterizedNode<K, V>
    ) : ParameterizedNode<K, V> {

        init {
            binder.initialize(next)
        }

        override fun loadAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
            binder.getAll(keys)

        override fun loadAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V> =
            binder.getAll(keys, parameterMap)

        override fun deleteAll(
            keys: Collection<@JvmSuppressWildcards K>,
            reason: Any?
        ) {
            next.deleteAll(keys, reason)
            binder.deleteAll(keys, reason)
        }
    }

    protected open class ParameterizedSimpleNode<K, V> protected constructor(
        binder: SimpleBinder.Parameterized<K, V>,
        next: ChainCacheImpl.Node<K, V>
    ) : ChainCacheImpl.SimpleNode<K, V>(binder, next), ParameterizedNode<K, V> {

        override fun loadAll(
            keys: Collection<@JvmSuppressWildcards K>,
            parameterMap: SortedMap<String, Any>
        ): Map<K, V> {
            val parameterizedBinder = binder as SimpleBinder.Parameterized<K, V>
            val map = parameterizedBinder.getAll(keys, parameterMap)
            if (map.size < keys.size) {
                if (binder is LockedBinder<*, *>) {
                    val missedKeys = missedKeys(keys, map)
                    val lockedBinder = binder as LockedBinder<*, *>
                    try {
                        lockedBinder.locker().locking(
                            lockedBinder.unwrap(),
                            missedKeys,
                            lockedBinder.waitDuration(),
                            lockedBinder.leaseDuration()!!,
                            object : CacheLocker.Action {
                                override fun execute(locked: Boolean) {
                                    loadAllFromNext(
                                        missedKeys,
                                        parameterMap,
                                        map as MutableMap<K, V>,
                                        false
                                    )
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
                    loadAllFromNext(
                        missedKeys(keys, map),
                        parameterMap,
                        map as MutableMap<K, V>,
                        true
                    )
                }
            }
            return map
        }

        private fun loadAllFromNext(
            missedKeys: Set<K>,
            parameterMap: SortedMap<String, Any>,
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
                (binder as SimpleBinder.Parameterized<K, V>).setAll(
                    mapFromNext,
                    parameterMap
                )
            }
            loadedMap.putAll(mapFromNext)
        }

        companion object {
            @JvmSynthetic
            fun <K, V> create(
                binder: SimpleBinder.Parameterized<K, V>,
                next: ChainCacheImpl.Node<K, V>
            ): ParameterizedSimpleNode<K, V> = ParameterizedSimpleNode(binder, next)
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
