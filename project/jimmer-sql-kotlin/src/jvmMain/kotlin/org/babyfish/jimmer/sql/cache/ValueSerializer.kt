package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonConverter
import org.babyfish.jimmer.json.JsonReader
import org.babyfish.jimmer.json.JsonTypeFactory
import org.babyfish.jimmer.json.JsonWriter
import org.babyfish.jimmer.json.Node
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.exception.SerializationException
import java.lang.reflect.Type
import java.nio.charset.StandardCharsets
import java.util.LinkedHashMap
import java.util.function.Function

open class ValueSerializer<T> private constructor(
    type: ImmutableType?,
    prop: ImmutableProp?,
    codec: JsonCodec
) {

    private val jsonReader: JsonReader<T>

    private val jsonWriter: JsonWriter<in T>

    private val discriminatorPropName: String?

    private val discriminatorType: Class<*>?

    private val inheritanceInfo: InheritanceInfo?

    private val typeByDiscriminator: Map<Any?, ImmutableType>?

    private val treeReader: JsonReader<Node>?

    private val jsonConverter: JsonConverter?

    init {
        if ((type == null) == (prop == null)) {
            throw IllegalArgumentException("Internal bug: nullity of type and prop must be different")
        }
        val valueTypeObj = valueType(type, prop)
        jsonReader = codec.readerFor<T>(valueTypeObj)
        // Entity payloads include properties of the concrete subtype, even in a base type cache.
        jsonWriter = if (type != null) {
            codec.writer()
        } else {
            codec.writerFor<T>(valueTypeObj)
        }
        val info = if (type != null) type.inheritanceInfo else null
        inheritanceInfo = info
        if (info != null && type != null && type.hasDerivedTypes()) {
            val discriminatorProp = info.discriminatorProp
            discriminatorPropName = discriminatorProp.name
            discriminatorType = discriminatorProp.returnClass
            typeByDiscriminator = info.getDiscriminatorTypeMap(type)
            treeReader = codec.treeReader()
            jsonConverter = codec.converter()
        } else {
            discriminatorPropName = null
            discriminatorType = null
            typeByDiscriminator = null
            treeReader = null
            jsonConverter = null
        }
    }

    constructor(type: ImmutableType) : this(type, null, JsonCodec.jsonCodec())

    constructor(prop: ImmutableProp) : this(null, prop, JsonCodec.jsonCodec())

    constructor(type: ImmutableType, codec: JsonCodec) : this(type, null, codec)

    constructor(prop: ImmutableProp, codec: JsonCodec) : this(null, prop, codec)

    fun serialize(value: T): ByteArray {
        if (value == null) {
            return NULL_BYTES.copyOf()
        }
        try {
            return jsonWriter.writeAsBytes(value)
        } catch (ex: Exception) {
            throw SerializationException(ex)
        }
    }

    fun <K> serialize(map: Map<K, @JvmSuppressWildcards T>): Map<K, ByteArray> {
        val serializedMap = LinkedHashMap<K, ByteArray>((map.size * 4 + 2) / 3)
        for (e in map.entries) {
            serializedMap[e.key] = serialize(e.value)
        }
        return serializedMap
    }

    fun <K1, K2> serialize(
        map: Map<K1, @JvmSuppressWildcards T>,
        keyMapper: Function<K1, K2>
    ): Map<K2, ByteArray> {
        val serializedMap = LinkedHashMap<K2, ByteArray>((map.size * 4 + 2) / 3)
        for (e in map.entries) {
            serializedMap[keyMapper.apply(e.key)] = serialize(e.value)
        }
        return serializedMap
    }

    @Suppress("UNCHECKED_CAST")
    fun deserialize(value: ByteArray?): T {
        if (value == null || value.isEmpty() || value.contentEquals(NULL_BYTES)) {
            return null as T
        }
        try {
            if (typeByDiscriminator != null) {
                val propName = discriminatorPropName!!
                val discType = discriminatorType!!
                val typeMap = typeByDiscriminator!!
                val converter = jsonConverter!!
                val node = treeReader!!.read(value)
                val discriminatorNode = node.get(propName)
                if (discriminatorNode == null || discriminatorNode.isNull()) {
                    throw IllegalArgumentException(
                        "The serialized polymorphic object does not contain discriminator property \"" +
                            propName +
                            "\""
                    )
                }
                val discriminator: Any? = if (discriminatorNode.canCastTo(discType)) {
                    discriminatorNode.castTo(discType)
                } else {
                    discriminatorNode.convertTo(discType, converter)
                }
                val actualType = typeMap[discriminator]
                if (actualType == null) {
                    throw IllegalArgumentException(
                        "The serialized polymorphic object has illegal discriminator \"" +
                            discriminator +
                            "\""
                    )
                }
                return loadDiscriminator(
                    node.convertTo(actualType.javaClass, converter) as T
                )
            }
            val result = jsonReader.read(value)
            return if (inheritanceInfo != null) loadDiscriminator(result) else result
        } catch (ex: Exception) {
            throw SerializationException(ex)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadDiscriminator(value: T): T {
        val spi = value as ImmutableSpi
        val actualType = spi.__type()
        val info = inheritanceInfo!!
        val discriminatorProp = info.getDiscriminatorProp(actualType)
        val discriminator = info.getDiscriminatorValue(actualType)
        return Internal.produce(actualType, spi) { draft ->
            (draft as DraftSpi).__set(discriminatorProp.id, discriminator)
        } as T
    }

    fun <K> deserialize(map: Map<K, @JvmSuppressWildcards ByteArray>): Map<K, T> {
        val deserializedMap = LinkedHashMap<K, T>((map.size * 4 + 2) / 3)
        for (e in map.entries) {
            deserializedMap[e.key] = deserialize(e.value)
        }
        return deserializedMap
    }

    fun <K1, K2> deserialize(
        map: Map<K1, @JvmSuppressWildcards ByteArray>,
        keyMapper: Function<K1, K2>
    ): Map<K2, T> {
        val deserializedMap = LinkedHashMap<K2, T>((map.size * 4 + 2) / 3)
        for (e in map.entries) {
            deserializedMap[keyMapper.apply(e.key)] = deserialize(e.value)
        }
        return deserializedMap
    }

    fun <K> deserialize(
        keys: Collection<@JvmSuppressWildcards K>,
        values: Collection<ByteArray?>
    ): Map<K, T> {
        val deserializedMap = LinkedHashMap<K, T>((keys.size * 4 + 2) / 3)
        val keyItr = keys.iterator()
        val byteArrItr = values.iterator()
        while (keyItr.hasNext() && byteArrItr.hasNext()) {
            val key = keyItr.next()
            val byteArr = byteArrItr.next()
            if (byteArr != null) {
                deserializedMap[key] = deserialize(byteArr)
            }
        }
        return deserializedMap
    }

    companion object {

        private val NULL_BYTES = "<null>".toByteArray(StandardCharsets.UTF_8)

        private fun valueType(type: ImmutableType?, prop: ImmutableProp?): Type {
            if (prop == null) {
                return type!!.javaClass
            } else if (prop.isAssociation(TargetLevel.ENTITY)) {
                val targetIdProp = prop.targetType.idProp
                return if (prop.isReferenceList(TargetLevel.OBJECT)) {
                    JsonTypeFactory.constructListType(
                        Classes.boxTypeOf(targetIdProp.elementClass)
                    )
                } else {
                    targetIdProp.elementClass
                }
            } else {
                return prop.genericType
            }
        }
    }
}
