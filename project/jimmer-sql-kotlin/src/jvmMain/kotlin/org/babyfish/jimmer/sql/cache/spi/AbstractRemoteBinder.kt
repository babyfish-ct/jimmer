package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.ValueSerializer
import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import java.time.Duration
import java.util.LinkedHashSet
import java.util.concurrent.ThreadLocalRandom

abstract class AbstractRemoteBinder<K, V> protected constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    jsonCodec: JsonCodec,
    keyPrefixProvider: RemoteKeyPrefixProvider?,
    duration: Duration,
    randomPercent: Int
) : AbstractTrackingProducerBinder<K>(type, prop, tracker), LockableBinder<K, V> {

    @JvmField
    val jsonCodec: JsonCodec

    @JvmField
    val keyPrefixProvider: RemoteKeyPrefixProvider

    private val keyPrefix: String

    private val minMills: Long

    private val maxMillis: Long

    @JvmField
    val valueSerializer: ValueSerializer<V>

    init {
        this.jsonCodec = jsonCodec
        this.keyPrefixProvider = keyPrefixProvider ?: RemoteKeyPrefixProvider.DEFAULT
        if ((type == null) == (prop == null)) {
            throw IllegalArgumentException("The nullity of type and prop cannot be same")
        }
        if (randomPercent < 0 || randomPercent > 99) {
            throw IllegalArgumentException("randomPercent must between 0 and 99")
        }
        this.keyPrefix = if (type != null) {
            getKeyPrefix(type)
        } else {
            getKeyPrefix(prop!!)
        }
        val millis = duration.toMillis()
        this.minMills = millis - randomPercent * millis / 100
        this.maxMillis = millis + randomPercent * millis / 100
        this.valueSerializer = if (type != null) {
            ValueSerializer(type, this.jsonCodec)
        } else {
            ValueSerializer(prop!!, this.jsonCodec)
        }
    }

    final override fun deleteAllKeys(keys: Collection<@JvmSuppressWildcards K>) {
        deleteAllSerializedKeys(serializedKeys(keys))
    }

    protected abstract fun deleteAllSerializedKeys(serializedKeys: List<String>)

    final override fun keyPrefix(): String = keyPrefix

    protected open fun getKeyPrefix(type: ImmutableType): String =
        keyPrefixProvider.typeKeyPrefix(type)

    protected open fun getKeyPrefix(prop: ImmutableProp): String =
        keyPrefixProvider.propKeyPrefix(prop)

    protected open fun nextExpireMillis(): Long =
        ThreadLocalRandom.current().nextLong(minMills, maxMillis)

    fun serializedKey(key: K): String = keyPrefix + key

    fun serializedKeys(keys: Collection<@JvmSuppressWildcards K>): List<String> {
        val keyCollection: Collection<K> =
            if (keys is Set<*>) keys else LinkedHashSet(keys)
        return keyCollection.map { serializedKey(it) }
    }

    protected abstract class AbstractBuilder<K, V, B : AbstractBuilder<K, V, B>> protected constructor(
        @JvmField protected val type: ImmutableType?,
        @JvmField protected val prop: ImmutableProp?,
        @JvmField protected val jsonCodec: JsonCodec
    ) {

        @JvmField
        protected var tracker: CacheTracker? = null

        @JvmField
        protected var keyPrefixProvider: RemoteKeyPrefixProvider? = null

        @JvmField
        protected var duration: Duration? = Duration.ofMinutes(30)

        @JvmField
        protected var randomPercent: Int = 30

        @Suppress("UNCHECKED_CAST")
        open fun publish(tracker: CacheTracker?): B {
            this.tracker = tracker
            return this as B
        }

        @Suppress("UNCHECKED_CAST")
        open fun keyPrefixProvider(keyPrefixProvider: RemoteKeyPrefixProvider?): B {
            this.keyPrefixProvider = keyPrefixProvider
            return this as B
        }

        @Suppress("UNCHECKED_CAST")
        open fun duration(duration: Duration?): B {
            this.duration = duration
            return this as B
        }

        @Suppress("UNCHECKED_CAST")
        open fun randomPercent(randomPercent: Int): B {
            this.randomPercent = randomPercent
            return this as B
        }
    }
}
