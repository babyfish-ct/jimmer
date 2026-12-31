package org.babyfish.jimmer.sql.cache.redis.quarkus

import io.quarkus.redis.datasource.RedisDataSource
import io.quarkus.redis.datasource.hash.HashCommands
import io.quarkus.redis.datasource.value.GetExArgs
import io.quarkus.redis.datasource.value.ValueCommands
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteHashBinder
import java.time.Duration
import java.util.ArrayList

/**
 * framework-related classes should not be included in the jimmer-sql module.<br></br>
 * <br></br>
 * Redis-related caching should be implemented through framework-specific extensions.
 *
 * @see "io.quarkiverse.jimmer.runtime.cache.RedisCacheCreator(Provided by https://github.com/flynndi/quarkus-jimmer-extension)"
 */
@Deprecated("framework-related class")
open class RedisHashBinder<K, V> protected constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    jsonCodec: JsonCodec,
    keyPrefixProvider: RemoteKeyPrefixProvider?,
    duration: Duration,
    randomPercent: Int,
    redisDataSource: RedisDataSource
) : AbstractRemoteHashBinder<K, V>(
    type,
    prop,
    tracker,
    jsonCodec,
    keyPrefixProvider,
    duration,
    randomPercent
) {

    private val hashCommands: HashCommands<String, String, ByteArray> =
        redisDataSource.hash(ByteArray::class.java)

    private val valueCommands: ValueCommands<String, ByteArray> =
        redisDataSource.value(ByteArray::class.java)

    override fun read(keys: Collection<String>, hashKey: String): List<ByteArray?>? {
        if (keys.isEmpty()) {
            return null
        }
        val list = ArrayList<ByteArray?>()
        for (key in keys) {
            list.add(hashCommands.hget(key, hashKey))
        }
        return list
    }

    override fun write(map: Map<String, ByteArray>, hashKey: String) {
        for ((key, value) in map) {
            hashCommands.hset(key, hashKey, value)
            for (innerKey in map.keys) {
                valueCommands.getex(innerKey, GetExArgs().px(nextExpireMillis()))
            }
        }
    }

    override fun deleteAllSerializedKeys(serializedKeys: List<String>) {
        for (key in serializedKeys) {
            valueCommands.getdel(key)
        }
    }

    override fun matched(reason: Any?): Boolean = "redis" == reason

    @Suppress("EXPOSED_SUPER_CLASS")
    class Builder<K, V> protected constructor(
        type: ImmutableType?,
        prop: ImmutableProp?,
        jsonCodec: JsonCodec
    ) : AbstractRemoteBinder.AbstractBuilder<K, V, Builder<K, V>>(type, prop, jsonCodec) {

        private var redisDataSource: RedisDataSource? = null

        fun redis(redisDataSource: RedisDataSource?): Builder<K, V> {
            this.redisDataSource = redisDataSource
            return this
        }

        fun build(): RedisHashBinder<K, V> {
            val redisDataSource = this.redisDataSource
                ?: throw IllegalStateException("RedisDataSource has not been specified")
            return RedisHashBinder(
                type,
                prop,
                tracker,
                jsonCodec,
                keyPrefixProvider,
                duration!!,
                randomPercent,
                redisDataSource
            )
        }

        companion object {
            internal fun <K, V> create(
                type: ImmutableType?,
                prop: ImmutableProp?,
                jsonCodec: JsonCodec
            ): Builder<K, V> = Builder(type, prop, jsonCodec)
        }
    }

    companion object {

        @JvmStatic
        fun <K, V> forProp(prop: ImmutableProp, jsonCodec: JsonCodec): Builder<K, V> =
            Builder.create(null, prop, jsonCodec)
    }
}
