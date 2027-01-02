package org.babyfish.jimmer.json

import java.io.Writer
import java.lang.reflect.Type

/** JSON operations associated with one configured mapper. */
actual interface JsonCodec {

    fun <T> reader(type: JsonType<T>): JsonReader<T> = readerFor<T>(type.type)

    fun <T> writer(type: JsonType<T>): JsonWriter<T> = writerFor<T>(type.type)

    fun <T> readerFor(type: Type?): JsonReader<T>

    fun <T> readerFor(type: Class<T>): JsonReader<T> = readerFor<T>(type as Type)

    fun <T> readerFor(creator: TypeCreator): JsonReader<T> =
        readerFor<T>(creator.createType(JsonTypeFactory))

    fun <T> readerForArrayOf(type: Class<T>): JsonReader<Array<T>> =
        readerFor<Array<T>>(TypeCreator { tf -> tf.constructArrayType(type) })

    fun <T> readerForListOf(type: Class<T>): JsonReader<List<T>> =
        readerFor<List<T>>(TypeCreator { tf -> tf.constructListType(type) })

    fun <V> readerForMapOf(type: Class<V>): JsonReader<Map<String, V>> =
        readerForMapOf(String::class.java, type)

    fun <K, V> readerForMapOf(key: Class<K>, value: Class<V>): JsonReader<Map<K, V>> =
        readerFor<Map<K, V>>(TypeCreator { tf -> tf.constructMapType(key, value) })

    fun writer(): JsonWriter<Any?>

    fun <T> writerFor(type: Type?): JsonWriter<T>

    fun <T> writerFor(creator: TypeCreator): JsonWriter<T> =
        writerFor<T>(creator.createType(JsonTypeFactory))

    fun treeReader(): JsonReader<Node>

    /**
     * Writes a JSON tree composed of string-keyed maps, lists, scalars and null.
     * Keys and explicit nulls are part of the document. Implementations with configurable
     * object mapping must bypass naming, inclusion and polymorphic type settings here.
     * The caller owns the writer.
     */
    @Throws(Exception::class)
    fun writeTree(target: Writer, tree: Any?) {
        target.write(writer().withDefaultPrettyPrinter().writeAsString(tree))
    }

    fun converter(): JsonConverter

    @Throws(Exception::class)
    fun <T> fromTree(node: Node, type: JsonType<T>): T =
        converter().convert<T>(node.toJavaValue(), type.type)

    @Throws(Exception::class)
    fun <T> toTree(value: T, type: JsonType<T>): Node =
        treeReader().read(writer(type).writeAsBytes(value))

    companion object {

        @JvmStatic
        fun jsonCodec(): JsonCodec = JsonCodecs.defaultCodec()
    }
}
