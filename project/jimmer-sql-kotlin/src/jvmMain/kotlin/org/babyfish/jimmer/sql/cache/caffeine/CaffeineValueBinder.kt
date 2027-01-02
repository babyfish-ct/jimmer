package org.babyfish.jimmer.sql.cache.caffeine

import com.github.benmanes.caffeine.cache.CacheLoader
import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.LoadingCache
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.chain.CacheChain
import org.babyfish.jimmer.sql.cache.chain.LoadingBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractTrackingConsumerBinder
import java.time.Duration
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashSet

open class CaffeineValueBinder<K : Any, V> protected constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    private val maximumSize: Int,
    private val duration: Duration
) : AbstractTrackingConsumerBinder<K>(type, prop, tracker), LoadingBinder<K, V> {

    // Caffeine does not support null value, use `Ref` as a wrapper
    private var loadingCache: LoadingCache<K, Ref<V>>? = null

    override fun initialize(chain: CacheChain<K, V>) {
        loadingCache = Caffeine
            .newBuilder()
            .maximumSize(maximumSize.toLong())
            .expireAfterWrite(duration)
            .build<K, Ref<V>>(
                object : CacheLoader<K, Ref<V>> {

                    override fun load(key: K): Ref<V>? {
                        val map = chain.loadAll(Collections.singleton(key))
                        val value = map[key]
                        if (value != null || map.containsKey(key)) {
                            return Ref.of(value)
                        }
                        return null
                    }

                    @Suppress("UNCHECKED_CAST")
                    // For Caffeine 2.X
                    override fun loadAll(keys: Iterable<K>): Map<K, Ref<V>> {
                        val keyCollection: Collection<K> =
                            if (keys is Collection<*>) {
                                keys as Collection<K>
                            } else {
                                LinkedHashSet<K>().apply {
                                    for (k in keys) {
                                        add(k)
                                    }
                                }
                            }
                        return loadAllImpl(keyCollection)
                    }

                    @Suppress("UNCHECKED_CAST")
                    // For Caffeine 3.X
                    fun loadAll(keys: Set<out K>): Map<out K, Ref<V>> =
                        loadAllImpl(keys as Collection<K>)

                    private fun loadAllImpl(keys: Collection<K>): Map<K, Ref<V>> {
                        val map = chain.loadAll(keys)
                        val result = HashMap<K, Ref<V>>((map.size * 4 + 2) / 3)
                        for (e in map.entries) {
                            result[e.key] = Ref.of(e.value)
                        }
                        return result
                    }
                }
            )
    }

    @Suppress("UNCHECKED_CAST")
    override fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> {
        val map = loadingCache!!.getAll(keys)
        val convertedMap = HashMap<K, V>((map.size * 4 + 2) / 3)
        for (e in map.entries) {
            convertedMap[e.key] = e.value.value as V
        }
        return convertedMap
    }

    public override fun deleteAllImpl(keys: Collection<K>) {
        loadingCache!!.invalidateAll(keys)
    }

    protected override fun invalidateAll() {
        loadingCache!!.invalidateAll()
    }

    protected override fun matched(reason: Any?): Boolean =
        "caffeine".equals(reason)

    open class Builder<K : Any, V>(
        private val type: ImmutableType?,
        private val prop: ImmutableProp?
    ) {

        private var tracker: CacheTracker? = null

        private var maximumSize: Int = 100

        private var duration: Duration? = Duration.ofMinutes(1)

        open fun subscribe(tracker: CacheTracker?): Builder<K, V> {
            this.tracker = tracker
            return this
        }

        open fun maximumSize(maximumSize: Int): Builder<K, V> {
            this.maximumSize = maximumSize
            return this
        }

        open fun duration(duration: Duration?): Builder<K, V> {
            this.duration = duration
            return this
        }

        open fun build(): CaffeineValueBinder<K, V> =
            CaffeineValueBinder(
                type,
                prop,
                tracker,
                maximumSize,
                duration!!
            )
    }

    companion object {

        @JvmStatic
        fun <K : Any, V> forObject(type: ImmutableType): Builder<K, V> =
            Builder(type, null)

        @JvmStatic
        fun <K : Any, V> forProp(prop: ImmutableProp): Builder<K, V> =
            Builder(null, prop)
    }
}
