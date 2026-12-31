package org.babyfish.jimmer.sql.cache.caffeine

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.chain.SimpleBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractTrackingConsumerBinder
import java.time.Duration
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.SortedMap

open class CaffeineHashBinder<K, V>(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    maximumSize: Int,
    duration: Duration
) : AbstractTrackingConsumerBinder<K>(type, prop, tracker), SimpleBinder.Parameterized<K, V> {

    private val cache: Cache<K, Map<SortedMap<String, Any>, V>> = Caffeine
        .newBuilder()
        .maximumSize(maximumSize.toLong())
        .expireAfterWrite(duration)
        .build<K, Map<SortedMap<String, Any>, V>>()

    @Suppress("UNCHECKED_CAST")
    override fun getAll(
        keys: Collection<@JvmSuppressWildcards K>,
        parameterMap: SortedMap<String, Any>
    ): Map<K, V> {
        val resultMap = LinkedHashMap<K, V>((keys.size * 4 + 2) / 3)
        val subMapMap = cache.getAllPresent(keys)
        for ((key, subMap) in subMapMap) {
            val value = subMap[parameterMap]
            if (value != null || subMap.containsKey(parameterMap)) {
                resultMap[key] = value as V
            }
        }
        return resultMap
    }

    override fun setAll(
        map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>,
        parameterMap: SortedMap<String, Any>
    ) {
        val cacheMap = cache.asMap()
        for ((key, value) in map) {
            cacheMap.compute(key) { _, oldSubMap ->
                val subMap: MutableMap<SortedMap<String, Any>, V> =
                    if (oldSubMap != null) HashMap(oldSubMap) else HashMap()
                subMap[parameterMap] = value
                subMap
            }
        }
    }

    public override fun deleteAllImpl(keys: Collection<K>) {
        cache.invalidateAll(keys)
    }

    protected override fun invalidateAll() {
        cache.invalidateAll()
    }

    protected override fun matched(reason: Any?): Boolean =
        "caffeine".equals(reason)

    open class Builder<K, V>(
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

        open fun build(): CaffeineHashBinder<K, V> =
            CaffeineHashBinder(
                type,
                prop,
                tracker,
                maximumSize,
                duration!!
            )
    }

    companion object {

        @JvmStatic
        fun <K, V> forProp(prop: ImmutableProp): Builder<K, V> =
            Builder(null, prop)
    }
}
