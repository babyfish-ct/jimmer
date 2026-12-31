package org.babyfish.jimmer.sql.cache.redis.spring

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteValueBinder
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
open class RedisValueBinder<K, V> protected constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    jsonCodec: JsonCodec,
    keyPrefixProvider: RemoteKeyPrefixProvider?,
    duration: Duration,
    randomPercent: Int,
    operations: RedisOperations<String, ByteArray>
) : AbstractRemoteValueBinder<K, V>(
    type,
    prop,
    tracker,
    jsonCodec,
    keyPrefixProvider,
    duration,
    randomPercent
) {

    private val operations: RedisOperations<String, ByteArray> = operations

    override fun read(keys: Collection<String>): List<ByteArray?>? =
        operations.opsForValue().multiGet(keys)

    @Suppress("UNCHECKED_CAST")
    override fun write(map: Map<String, ByteArray>) {
        operations.executePipelined(
            object : SessionCallback<Void> {
                override fun <XK, XV> execute(pops: RedisOperations<XK, XV>): Void? {
                    val pipelinedOps = pops as RedisOperations<String, ByteArray>
                    pipelinedOps.opsForValue().multiSet(map)
                    for (key in map.keys) {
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
    ) : AbstractBuilder<K, V, Builder<K, V>>(type, prop, jsonCodec) {

        private var operations: RedisOperations<String, ByteArray>? = null

        fun redis(operations: RedisOperations<String, ByteArray>?): Builder<K, V> {
            this.operations = operations
            return this
        }

        fun redis(connectionFactory: RedisConnectionFactory?): Builder<K, V> {
            this.operations = RedisCaches.cacheRedisTemplate(connectionFactory!!)
            return this
        }

        fun build(): RedisValueBinder<K, V> {
            val operations = this.operations
                ?: throw IllegalStateException(
                    "Redis operations or redis connection factory has not been specified"
                )
            return RedisValueBinder(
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
        fun <K, V> forObject(type: ImmutableType, jsonCodec: JsonCodec): Builder<K, V> =
            Builder.create(type, null, jsonCodec)

        @JvmStatic
        fun <K, V> forProp(prop: ImmutableProp, jsonCodec: JsonCodec): Builder<K, V> =
            Builder.create(null, prop, jsonCodec)
    }
}
