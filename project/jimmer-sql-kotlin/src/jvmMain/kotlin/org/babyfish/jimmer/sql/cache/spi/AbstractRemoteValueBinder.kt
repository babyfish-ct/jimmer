package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import java.time.Duration

abstract class AbstractRemoteValueBinder<K, V> protected constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    tracker: CacheTracker?,
    jsonCodec: JsonCodec,
    keyPrefixProvider: RemoteKeyPrefixProvider?,
    duration: Duration,
    randomPercent: Int
) : AbstractRemoteBinder<K, V>(
    type,
    prop,
    tracker,
    jsonCodec,
    keyPrefixProvider,
    duration,
    randomPercent
) {

    final override fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> {
        val redisKeys = serializedKeys(keys)
        val values = read(redisKeys)
        return valueSerializer.deserialize(keys, values!!)
    }

    final override fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>) {
        val convertedMap = valueSerializer.serialize(map) { serializedKey(it) }
        write(convertedMap)
    }

    protected abstract fun read(keys: Collection<String>): List<ByteArray?>?

    protected abstract fun write(map: Map<String, ByteArray>)
}
