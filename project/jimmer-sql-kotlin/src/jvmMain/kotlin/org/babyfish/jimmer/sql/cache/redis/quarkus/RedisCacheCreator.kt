package org.babyfish.jimmer.sql.cache.redis.quarkus

import io.quarkus.redis.datasource.RedisDataSource
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.CacheCreator
import org.babyfish.jimmer.sql.cache.caffeine.CaffeineHashBinder
import org.babyfish.jimmer.sql.cache.caffeine.CaffeineValueBinder
import org.babyfish.jimmer.sql.cache.chain.ChainCacheBuilder
import org.babyfish.jimmer.sql.cache.chain.LoadingBinder
import org.babyfish.jimmer.sql.cache.chain.SimpleBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractCacheCreator
import java.util.Objects

/**
 * framework-related classes should not be included in the jimmer-sql module.<br></br>
 * <br></br>
 * Redis-related caching should be implemented through framework-specific extensions.
 *
 * @see "io.quarkiverse.jimmer.runtime.cache.RedisCacheCreator(Provided by https://github.com/flynndi/quarkus-jimmer-extension)"
 */
@Deprecated("framework-related class")
open class RedisCacheCreator : AbstractCacheCreator {

    constructor(redisDataSource: RedisDataSource?) :
        this(redisDataSource, JsonCodec.jsonCodec())

    constructor(redisDataSource: RedisDataSource?, jsonCodec: JsonCodec) :
        super(Root(redisDataSource, jsonCodec))

    protected constructor(cfg: AbstractCacheCreator.Cfg) : super(cfg)

    override fun <K, V> createForObject(type: ImmutableType): Cache<K, V> =
        ChainCacheBuilder<K, V>()
            .add(caffeineValueBinder<K, V>(type))
            .add(redisValueBinder<K, V>(type))
            .build()

    override fun <K, V> createForProp(prop: ImmutableProp, multiView: Boolean): Cache<K, V> {
        if (multiView) {
            return ChainCacheBuilder<K, V>()
                .add(caffeineHashBinder<K, V>(prop))
                .add(redisHashBinder<K, V>(prop))
                .build()
        }
        return ChainCacheBuilder<K, V>()
            .add(caffeineValueBinder<K, V>(prop))
            .add(redisValueBinder<K, V>(prop))
            .build()
    }

    override fun newArgs(cfg: AbstractCacheCreator.Cfg): Args = Args(cfg)

    override fun newCacheCreator(cfg: AbstractCacheCreator.Cfg): CacheCreator = RedisCacheCreator(cfg)

    @Suppress("UNCHECKED_CAST")
    private fun <K, V> caffeineValueBinder(type: ImmutableType): LoadingBinder<K, V>? {
        val args = args<Args>()
        if (!args.useLocalCache) {
            return null
        }
        return CaffeineValueBinder
            .forObject<Any, V>(type)
            .subscribe(args.tracker)
            .maximumSize(args.localCacheMaximumSize)
            .duration(args.localCacheDuration)
            .build() as LoadingBinder<K, V>
    }

    @Suppress("UNCHECKED_CAST")
    private fun <K, V> caffeineValueBinder(prop: ImmutableProp): LoadingBinder<K, V>? {
        val args = args<Args>()
        if (!args.useLocalCache) {
            return null
        }
        return CaffeineValueBinder
            .forProp<Any, V>(prop)
            .subscribe(args.tracker)
            .maximumSize(args.localCacheMaximumSize)
            .duration(args.localCacheDuration)
            .build() as LoadingBinder<K, V>
    }

    private fun <K, V> caffeineHashBinder(prop: ImmutableProp): SimpleBinder<K, V>? {
        val args = args<Args>()
        if (!args.useMultiViewLocalCache) {
            return null
        }
        return CaffeineHashBinder
            .forProp<K, V>(prop)
            .subscribe(args.tracker)
            .maximumSize(args.multiViewLocalCacheMaximumSize)
            .duration(args.multiViewLocalCacheDuration)
            .build()
    }

    private fun <K, V> redisValueBinder(type: ImmutableType): SimpleBinder<K, V> {
        val args = args<Args>()
        return RedisValueBinder
            .forObject<K, V>(type, args.jsonCodec)
            .publish(args.tracker)
            .keyPrefixProvider(args.keyPrefixProvider)
            .duration(args.duration)
            .randomPercent(args.randomDurationPercent)
            .redis(args.redisDataSource)
            .build()
            .lock(args.locker, args.lockWaitDuration, args.lockLeaseDuration)
    }

    private fun <K, V> redisValueBinder(prop: ImmutableProp): SimpleBinder<K, V> {
        val args = args<Args>()
        return RedisValueBinder
            .forProp<K, V>(prop, args.jsonCodec)
            .publish(args.tracker)
            .keyPrefixProvider(args.keyPrefixProvider)
            .duration(args.duration)
            .randomPercent(args.randomDurationPercent)
            .redis(args.redisDataSource)
            .build()
            .lock(args.locker, args.lockWaitDuration, args.lockLeaseDuration)
    }

    private fun <K, V> redisHashBinder(prop: ImmutableProp): SimpleBinder.Parameterized<K, V> {
        val args = args<Args>()
        return RedisHashBinder
            .forProp<K, V>(prop, args.jsonCodec)
            .publish(args.tracker)
            .keyPrefixProvider(args.keyPrefixProvider)
            .duration(args.multiVewDuration)
            .randomPercent(args.randomDurationPercent)
            .redis(args.redisDataSource)
            .build()
            .lock(args.locker, args.lockWaitDuration, args.lockLeaseDuration)
    }

    private class Root : AbstractCacheCreator.Cfg {

        @JvmField val redisDataSource: RedisDataSource

        @JvmField val jsonCodec: JsonCodec

        constructor(redisDataSource: RedisDataSource?, jsonCodec: JsonCodec) : super(null) {
            this.redisDataSource = Objects.requireNonNull(
                redisDataSource,
                "redisDataSource cannot be null"
            )!!
            this.jsonCodec = jsonCodec
        }
    }

    @Suppress("EXPOSED_SUPER_CLASS", "EXPOSED_SUPER_INTERFACE", "EXPOSED_PARAMETER_TYPE")
    class Args : AbstractCacheCreator.Args {

        @JvmField val redisDataSource: RedisDataSource

        @JvmField val jsonCodec: JsonCodec

        @Suppress("EXPOSED_PARAMETER_TYPE")
        constructor(cfg: AbstractCacheCreator.Cfg) : super(cfg) {
            val root = cfg.`as`(Root::class.java)!!
            this.redisDataSource = root.redisDataSource
            this.jsonCodec = root.jsonCodec
        }
    }
}
