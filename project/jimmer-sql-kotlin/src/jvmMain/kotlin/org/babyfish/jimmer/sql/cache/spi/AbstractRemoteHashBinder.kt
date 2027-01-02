package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonWriter
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.RemoteKeyPrefixProvider
import org.babyfish.jimmer.sql.cache.chain.LockableBinder
import org.babyfish.jimmer.sql.exception.SerializationException
import java.time.Duration
import java.util.Collections
import java.util.SortedMap

abstract class AbstractRemoteHashBinder<K, V> protected constructor(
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
), LockableBinder.Parameterized<K, V> {

    final override fun getAll(keys: Collection<@JvmSuppressWildcards K>): Map<K, V> =
        getAll(keys, Collections.emptySortedMap())

    final override fun setAll(map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>) {
        setAll(map, Collections.emptySortedMap())
    }

    final override fun getAll(
        keys: Collection<@JvmSuppressWildcards K>,
        parameterMap: SortedMap<String, Any>
    ): Map<K, V> {
        val redisKeys = serializedKeys(keys)
        val hashKey = hashKey(parameterMap, jsonCodec.writer())
        val values = read(redisKeys, hashKey)
        return valueSerializer.deserialize(keys, values!!)
    }

    final override fun setAll(
        map: Map<@JvmSuppressWildcards K, @JvmSuppressWildcards V>,
        parameterMap: SortedMap<String, Any>
    ) {
        val convertedMap = valueSerializer.serialize(map) { serializedKey(it) }
        val hashKey = hashKey(parameterMap, jsonCodec.writer())
        write(convertedMap, hashKey)
    }

    protected abstract fun read(
        keys: Collection<String>,
        hashKey: String
    ): List<ByteArray?>?

    protected abstract fun write(map: Map<String, ByteArray>, hashKey: String)

    companion object {

        @JvmStatic
        fun hashKey(
            parameterMap: SortedMap<String, Any>,
            parameterWriter: JsonWriter<Any?>
        ): String {
            try {
                val builder = StringBuilder()
                builder.append('{')
                var addComma = false
                for ((key, value) in parameterMap) {
                    if (addComma) {
                        builder.append(',')
                    } else {
                        addComma = true
                    }
                    builder.append('"')
                    builder.append(key)
                    builder.append("\":")
                    appendParameter(builder, parameterWriter.writeAsString(value))
                }
                builder.append('}')
                return builder.toString()
            } catch (ex: Exception) {
                throw SerializationException(ex)
            }
        }

        // Existing hash fields use literal line and paragraph separators. Gson escapes both in JSON strings.
        private fun appendParameter(builder: StringBuilder, json: String) {
            if (!json.contains("\\u202")) {
                builder.append(json)
                return
            }
            var i = 0
            while (i < json.length) {
                var c = json[i]
                if (c == '\\') {
                    if (json.startsWith("u2028", i + 1) || json.startsWith("u2029", i + 1)) {
                        builder.append(if (json[i + 5] == '8') '\u2028' else '\u2029')
                        i += 6
                        continue
                    }
                    // Treat an escaped backslash as a pair, so the literal text "\\u2028" stays distinct.
                    builder.append(c)
                    i++
                    c = json[i]
                }
                builder.append(c)
                i++
            }
        }
    }
}
