package org.babyfish.jimmer.sql.cache.redis.quarkus

import io.quarkus.redis.datasource.RedisDataSource
import io.quarkus.redis.datasource.value.GetExArgs
import io.quarkus.redis.datasource.value.ValueCommands
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.spi.AbstractRemoteValueBinder
import java.time.Duration
import java.util.ArrayList
import java.util.Collections

/**
 * framework-related classes should not be included in the jimmer-sql module.<br></br>
 * <br></br>
 * Redis-related caching should be implemented through framework-specific extensions.
 *
 * @see "io.quarkiverse.jimmer.runtime.cache.RedisCacheCreator(Provided by https://github.com/flynndi/quarkus-jimmer-extension)"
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
    redisDataSource: RedisDataSource
) : AbstractRemoteValueBinder<K, V>(
    type,
    prop,
    tracker,
    jsonCodec,
    keyPrefixProvider,
    duration,
    randomPercent
) {

    private val operations: ValueCommands<String, ByteArray> =
        redisDataSource.value(ByteArray::class.java)

    override fun read(keys: Collection<String>): List<ByteArray?>? =
        multiGet(keys, operations)

    override fun write(map: Map<String, ByteArray>) {
        operations.mset(map)
        for (key in map.keys) {
            operations.getex(key, GetExArgs().px(nextExpireMillis()))
        }
    }

    override fun deleteAllSerializedKeys(serializedKeys: List<String>) {
        for (key in serializedKeys) {
            operations.getdel(key)
        }
    }

    override fun matched(reason: Any?): Boolean = "redis" == reason

    private fun multiGet(
        keys: Collection<String>,
        operations: ValueCommands<String, ByteArray>
    ): List<ByteArray?> {
        if (keys.isEmpty()) {
            return Collections.emptyList<ByteArray?>()
        }
        val array = keys.toTypedArray()
        val mGet = operations.mget(*array)
        return ArrayList<ByteArray?>(mGet.values)
    }

    @Suppress("EXPOSED_SUPER_CLASS")
    class Builder<K, V> protected constructor(
        type: ImmutableType?,
        prop: ImmutableProp?,
        jsonCodec: JsonCodec
    ) : AbstractBuilder<K, V, Builder<K, V>>(type, prop, jsonCodec) {

        private var redisDataSource: RedisDataSource? = null

        fun redis(redisDataSource: RedisDataSource?): Builder<K, V> {
            this.redisDataSource = redisDataSource
            return this
        }

        fun build(): RedisValueBinder<K, V> {
            val redisDataSource = this.redisDataSource
                ?: throw IllegalStateException("RedisDataSource has not been specified")
            return RedisValueBinder(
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
        fun <K, V> forObject(type: ImmutableType, jsonCodec: JsonCodec): Builder<K, V> =
            Builder.create(type, null, jsonCodec)

        @JvmStatic
        fun <K, V> forProp(prop: ImmutableProp, jsonCodec: JsonCodec): Builder<K, V> =
            Builder.create(null, prop, jsonCodec)
    }
}
