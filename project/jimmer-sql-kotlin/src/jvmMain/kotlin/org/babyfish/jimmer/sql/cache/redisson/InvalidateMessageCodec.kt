package org.babyfish.jimmer.sql.cache.redisson

import io.netty.buffer.Unpooled
import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonReader
import org.babyfish.jimmer.json.JsonWriter
import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.lang.Generics
import org.redisson.client.codec.BaseCodec
import org.redisson.client.protocol.Decoder
import org.redisson.client.protocol.Encoder
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.UUID

class InvalidateMessageCodec(codec: JsonCodec) : BaseCodec() {

    private val encoder: Encoder

    private val decoder: Decoder<Any>

    init {
        val stringWriter: JsonWriter<String> = codec.writerFor(String::class.java)
        val reader: JsonReader<Node> = codec.treeReader()
        encoder = Encoder { value ->
            val message = value as InvalidateMessage
            try {
                val idClass = Classes.boxTypeOf(message.resolveType().idProp.elementClass)
                val propName = message.propName
                // Older listeners require a literal null member for an entity-wide event.
                val json = "{\"trackerId\":" +
                    stringWriter.writeAsString(message.trackerId.toString()) +
                    ",\"typeName\":" +
                    stringWriter.writeAsString(message.typeName) +
                    ",\"propName\":" +
                    (if (propName == null) "null" else stringWriter.writeAsString(propName)) +
                    ",\"ids\":" +
                    codec.writerFor<Collection<*>> { tf ->
                        tf.constructCollectionType(Collection::class.java, idClass)
                    }.writeAsString(message.ids) + '}'
                Unpooled.copiedBuffer(json, StandardCharsets.UTF_8)
            } catch (ex: Exception) {
                throw IOException("Cannot encode cache invalidation", ex)
            }
        }
        decoder = Decoder<Any> { buf, state ->
            try {
                val node = reader.read(buf.toString(StandardCharsets.UTF_8))
                val propName = node.get("propName")
                val message = InvalidateMessage(
                    UUID.fromString(
                        node.get("trackerId")!!.convertTo(
                            String::class.java,
                            codec.converter()
                        )
                    ),
                    node.get("typeName")!!.convertTo(
                        String::class.java,
                        codec.converter()
                    ),
                    if (propName == null || propName.isNull()) null else propName.convertTo(
                        String::class.java,
                        codec.converter()
                    )
                )
                val idClass = Classes.boxTypeOf(message.resolveType().idProp.elementClass)
                message.ids = node.get("ids")!!.convertTo<Collection<*>>(
                    Generics.makeParameterizedType(List::class.java, idClass),
                    codec.converter()
                )
                message
            } catch (ex: Exception) {
                throw IOException("Cannot decode cache invalidation", ex)
            }
        }
    }

    override fun getValueEncoder(): Encoder = encoder

    override fun getValueDecoder(): Decoder<Any> = decoder
}
