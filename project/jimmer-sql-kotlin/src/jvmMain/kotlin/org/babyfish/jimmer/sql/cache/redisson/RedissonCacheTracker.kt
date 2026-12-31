package org.babyfish.jimmer.sql.cache.redisson

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.sql.cache.CacheTracker
import org.babyfish.jimmer.sql.cache.spi.AbstractCacheTracker
import org.redisson.api.RTopic
import org.redisson.api.RedissonClient
import org.redisson.api.listener.BaseStatusListener
import org.redisson.api.listener.MessageListener
import org.redisson.client.codec.Codec
import java.lang.reflect.Method
import java.util.UUID

open class RedissonCacheTracker : AbstractCacheTracker {

    private val trackerId: UUID = UUID.randomUUID()

    private val topic: RTopic

    constructor(redissonClient: RedissonClient) : this(topic(redissonClient))

    constructor(redissonClient: RedissonClient, jsonCodec: JsonCodec) :
        this(redissonClient.getTopic(CHANNEL, InvalidateMessageCodec(jsonCodec)))

    private constructor(topic: RTopic) {
        this.topic = topic
        topic.addListener(
            InvalidateMessage::class.java,
            object : MessageListener<InvalidateMessage> {
                override fun onMessage(channel: CharSequence, msg: InvalidateMessage) {
                    if (!msg.trackerId.equals(trackerId)) { // "Eq" means same JVM
                        firer().invalidate(msg.toEvent())
                    }
                }
            }
        )
        topic.addListener(
            object : BaseStatusListener() {
                override fun onSubscribe(channel: String) {
                    firer().reconnect()
                }
            }
        )
    }

    override fun publishInvalidationEvent(event: CacheTracker.InvalidateEvent) {
        topic.publish(
            InvalidateMessage(
                trackerId,
                event
            )
        )
    }

    companion object {

        private const val CHANNEL = "_jimmer_:invalidate"

        private fun topic(client: RedissonClient): RTopic {
            val original = client.config.codec
            val selected = topicCodec(original)
            return if (selected === original) {
                client.getTopic(CHANNEL)
            } else {
                client.getTopic(CHANNEL, selected)
            }
        }

        @JvmStatic
        fun topicCodec(codec: Codec?): Codec? {
            var type: Class<*>? = codec?.javaClass
            while (type != null) {
                if (type.name == "org.redisson.codec.TypedJsonJacksonCodec") {
                    // Redisson's typed mapper omits null fields. Older listeners require "propName": null.
                    try {
                        val getter: Method = type.getMethod("getObjectMapper")
                        val adapter = Class.forName(
                            "org.babyfish.jimmer.jackson.v2.JsonCodecV2"
                        ).asSubclass(JsonCodec::class.java)
                        val json = adapter.getConstructor(getter.returnType).newInstance(
                            getter.invoke(codec)
                        ) as JsonCodec
                        return InvalidateMessageCodec(json)
                    } catch (ex: ReflectiveOperationException) {
                        throw IllegalStateException(
                            "Install jimmer-json-jackson2 for Redisson's TypedJsonJacksonCodec",
                            ex
                        )
                    }
                }
                type = type.superclass
            }
            return codec
        }
    }
}
