package org.babyfish.jimmer.json

import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.Reader
import java.io.Writer
import java.lang.reflect.Type
import java.nio.charset.StandardCharsets
import java.util.AbstractMap.SimpleImmutableEntry
import java.util.function.Function

/** Optional base for engines with string-based read/write entry points and ordinary Java value trees. */
abstract class AbstractJsonCodec : JsonCodec {

    protected abstract fun read(json: String, type: Type?): Any?

    /** A null type requests the runtime type. */
    protected abstract fun write(value: Any?, type: Type?, pretty: Boolean): String

    override fun <T> readerFor(type: Type?): JsonReader<T> = object : JsonReader<T> {
        @Suppress("UNCHECKED_CAST")
        override fun read(json: String): T = this@AbstractJsonCodec.read(json, type) as T

        override fun read(json: ByteArray): T = read(String(json, StandardCharsets.UTF_8))

        @Throws(IOException::class)
        override fun read(reader: Reader): T {
            val builder = StringBuilder()
            val buffer = CharArray(4096)
            while (true) {
                val count = reader.read(buffer)
                if (count == -1) break
                builder.append(buffer, 0, count)
            }
            return read(builder.toString())
        }

        @Throws(IOException::class)
        override fun read(stream: InputStream): T =
            read(InputStreamReader(stream, StandardCharsets.UTF_8))
    }

    override fun writer(): JsonWriter<Any?> = WriterImpl<Any?>(null, false)

    override fun <T> writerFor(type: Type?): JsonWriter<T> = WriterImpl<T>(type, false)

    private inner class WriterImpl<T>(
        private val type: Type?,
        private val pretty: Boolean
    ) : JsonWriter<T> {

        override fun withDefaultPrettyPrinter(): JsonWriter<T> =
            if (pretty) this else WriterImpl<T>(type, true)

        override fun writeAsString(value: T): String =
            this@AbstractJsonCodec.write(value, type, pretty)

        override fun writeAsBytes(value: T): ByteArray =
            writeAsString(value).toByteArray(StandardCharsets.UTF_8)

        @Throws(IOException::class)
        override fun write(writer: Writer, value: T) {
            writer.write(writeAsString(value))
        }

        @Throws(IOException::class)
        override fun write(stream: OutputStream, value: T) {
            stream.write(writeAsBytes(value))
        }
    }

    override fun converter(): JsonConverter = object : JsonConverter {
        @Suppress("UNCHECKED_CAST")
        override fun <T> convert(value: Any?, targetType: Type): T =
            this@AbstractJsonCodec.read(
                this@AbstractJsonCodec.write(value, null, false),
                targetType
            ) as T
    }

    override fun treeReader(): JsonReader<Node> {
        val objectType: Type = Any::class.java
        val objectReader = readerFor<Any?>(objectType)
        return MappingJsonReader(objectReader, Function<Any?, Node> { value -> ValueNode(value) })
    }

    private inner class ValueNode(private val value: Any?) : Node {

        override fun get(index: Int): Node? {
            val list = value as? List<*> ?: return null
            if (index < 0 || index >= list.size) {
                return null
            }
            return ValueNode(list[index])
        }

        override fun get(fieldName: String): Node? {
            val map = value as? Map<*, *> ?: return null
            if (!map.containsKey(fieldName)) {
                return null
            }
            return ValueNode(map[fieldName])
        }

        override fun fieldsIterator(): Iterator<Map.Entry<String, Node>> {
            val map = value as? Map<*, *>
                ?: return emptyList<Map.Entry<String, Node>>().iterator()
            return map.entries.asSequence().map { e ->
                SimpleImmutableEntry<String, Node>(e.key as String, ValueNode(e.value))
            }.iterator()
        }

        override fun kind(): Node.Kind {
            if (value == null) return Node.Kind.NULL
            if (value is List<*>) return Node.Kind.ARRAY
            if (value is Map<*, *>) return Node.Kind.OBJECT
            if (value is Number) return Node.Kind.NUMBER
            if (value is Boolean) return Node.Kind.BOOLEAN
            return Node.Kind.STRING
        }

        override fun size(): Int {
            if (value is Map<*, *>) {
                return value.size
            }
            return if (value is List<*>) value.size else 0
        }

        override fun toJavaValue(): Any? = value

        override fun equals(other: Any?): Boolean =
            other is Node && contentEquals(other)

        override fun hashCode(): Int = contentHashCode()

        override fun toString(): String =
            this@AbstractJsonCodec.write(value, null, false)
    }
}
