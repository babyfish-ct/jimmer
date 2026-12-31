package org.babyfish.jimmer.sql.cache.redis.spring

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteBinder
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteHashBinder
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.data.redis.core.RedisOperations
import org.springframework.data.redis.core.SessionCallback
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * framework-related classes should not be included in the jimmer-sql module.<br></br>
 * <br></br>
 * Redis-related caching should be implemented through framework-specific extensions.
 *
 * @see "org.babyfish.jimmer.spring.cache.RedisHashBinder(Provided by jimmer-spring-boot-starter)"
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
    operations: RedisOperations<String, ByteArray>
) : AbstractRemoteHashBinder<K, V>(
    type,
    prop,
    tracker,
    jsonCodec,
    keyPrefixProvider,
    duration,
    randomPercent
) {

    private val operations: RedisOperations<String, ByteArray> = operations

    @Suppress("UNCHECKED_CAST")
    override fun read(keys: Collection<String>, hashKey: String): List<ByteArray?>? =
        operations.executePipelined(
            object : SessionCallback<Void> {
                override fun <XK, XV> execute(pops: RedisOperations<XK, XV>): Void? {
                    val pipelinedOps = pops as RedisOperations<String, ByteArray>
                    for (key in keys) {
                        pipelinedOps.opsForHash<String, ByteArray>().get(key, hashKey)
                    }
                    return null
                }
            }
        ) as List<ByteArray?>?

    @Suppress("UNCHECKED_CAST")
    override fun write(map: Map<String, ByteArray>, hashKey: String) {
        operations.executePipelined(
            object : SessionCallback<Void> {
                override fun <XK, XV> execute(pops: RedisOperations<XK, XV>): Void? {
                    val pipelinedOps = pops as RedisOperations<String, ByteArray>
                    for ((key, value) in map) {
                        pipelinedOps.opsForHash<String, ByteArray>().put(key, hashKey, value)
                        pipelinedOps.expire(
                            key,
                            nextExpireMillis(),
                            TimeUnit.MILLISECONDS
                        )
                    }
                    return null
                }
            }
        )
    }

    override fun deleteAllSerializedKeys(serializedKeys: List<String>) {
        operations.delete(serializedKeys)
    }

    override fun matched(reason: Any?): Boolean = "redis" == reason

    @Suppress("EXPOSED_SUPER_CLASS")
    class Builder<K, V> protected constructor(
        type: ImmutableType?,
        prop: ImmutableProp?,
        jsonCodec: JsonCodec
    ) : AbstractRemoteBinder.AbstractBuilder<K, V, Builder<K, V>>(type, prop, jsonCodec) {

        private var operations: RedisOperations<String, ByteArray>? = null

        fun redis(operations: RedisOperations<String, ByteArray>?): Builder<K, V> {
            this.operations = operations
            return this
        }

        fun redis(connectionFactory: RedisConnectionFactory?): Builder<K, V> {
            this.operations = RedisCaches.cacheRedisTemplate(connectionFactory!!)
            return this
        }

        fun build(): RedisHashBinder<K, V> {
            val operations = this.operations
                ?: throw IllegalStateException(
                    "Redis operations or redis connection factory has not been specified"
                )
            return RedisHashBinder(
                type,
                prop,
                tracker,
                jsonCodec,
                keyPrefixProvider,
                duration!!,
                randomPercent,
                operations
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
