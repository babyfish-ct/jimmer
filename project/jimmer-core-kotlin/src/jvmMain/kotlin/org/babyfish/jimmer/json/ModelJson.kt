package org.babyfish.jimmer.json

import org.babyfish.jimmer.json.converter.ConverterMetadata
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import java.beans.ConstructorProperties
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Constructor
import java.lang.reflect.GenericArrayType
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType
import java.util.ArrayList
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.LinkedList
import java.util.Optional
import java.util.Queue
import java.util.SortedMap
import java.util.SortedSet
import java.util.TreeMap
import java.util.TreeSet

/** The Jimmer model rules shared by JSON adapters. Native scalar and bean handling is delegated. */
object ModelJson {

    fun interface Conversion {
        fun apply(type: Type?, value: Any?): Any?
    }

    @JvmStatic
    fun rawType(type: Type?): Class<*> {
        if (type is ParameterizedType) {
            return type.rawType as Class<*>
        }
        if (type is WildcardType) {
            return rawType(type.upperBounds[0])
        }
        if (type is GenericArrayType) {
            return ReflectArray.newInstance(rawType(type.genericComponentType), 0).javaClass
        }
        return if (type is Class<*>) type else Any::class.java
    }

    @JvmStatic
    fun supports(type: Type?): Boolean {
        val raw = rawType(type)
        if (raw.isArray) {
            return supports(componentType(type))
        }
        if (type is ParameterizedType &&
            (Iterable::class.java.isAssignableFrom(raw) || Map::class.java.isAssignableFrom(raw))
        ) {
            val args = type.actualTypeArguments
            return supports(args[args.size - 1])
        }
        return EnumJson.find(raw) != null || DtoJsonBinding.find(raw) != null ||
            ImmutableType.tryGet(raw) != null || CONSTRUCTORS.get(raw).isPresent
    }

    @JvmStatic
    fun encode(type: Type?, value: Any?, fallback: Conversion): Any? {
        if (value == null) {
            return null
        }
        if (value is Enum<*>) {
            val mapping = EnumJson.find(value.declaringJavaClass)
            if (mapping != null) {
                return mapping.encode(value)
            }
        }
        val raw = rawType(type)
        var dto = DtoJsonBinding.find(raw)
        if (dto == null) {
            dto = DtoJsonBinding.find(value.javaClass)
        }
        if (dto != null) {
            return writeDto(dto, value, fallback)
        }
        if (value is ImmutableSpi) {
            return writeImmutable(value, fallback)
        }
        if (value is Iterable<*>) {
            val element = argument(type, Iterable::class.java, 0)
            val result = ArrayList<Any?>()
            for (item in value) {
                result.add(encode(element, item, fallback))
            }
            return result
        }
        if (value.javaClass.isArray && supports(componentType(type))) {
            val result = ArrayList<Any?>()
            for (i in 0 until ReflectArray.getLength(value)) {
                result.add(encode(componentType(type), ReflectArray.get(value, i), fallback))
            }
            return result
        }
        if (value is Map<*, *> && supports(argument(type, Map::class.java, 1))) {
            val result = LinkedHashMap<String, Any?>()
            val element = argument(type, Map::class.java, 1)
            for (e in value.entries) {
                result[e.key!!.toString()] = encode(element, e.value, fallback)
            }
            return result
        }
        val constructor = CONSTRUCTORS.get(raw).orElse(null)
        if (constructor != null) {
            val result = LinkedHashMap<String, Any?>()
            for (i in constructor.names.indices) {
                result[constructor.names[i]] = encode(
                    constructor.type(type!!, i),
                    constructor.get(value, i),
                    fallback
                )
            }
            return result
        }
        return fallback.apply(if (raw == Any::class.java) value.javaClass else type, value)
    }

    @JvmStatic
    fun decode(type: Type?, value: Any?, fallback: Conversion): Any? {
        if (value == null) {
            return null
        }
        val raw = rawType(type)
        val enumJson = EnumJson.find(raw)
        if (enumJson != null) {
            return enumJson.decode(value)
        }
        val dto = DtoJsonBinding.find(raw)
        if (dto != null) {
            return readDto(dto, type, objectValue(value, type), fallback)
        }
        val model = ImmutableType.tryGet(raw)
        if (model != null) {
            return readImmutable(model, objectValue(value, type), fallback)
        }
        if (raw.isArray && supports(componentType(type))) {
            val items = value as List<*>
            val result = ReflectArray.newInstance(raw.componentType, items.size)
            for (i in items.indices) {
                ReflectArray.set(result, i, decode(componentType(type), items[i], fallback))
            }
            return result
        }
        if (Iterable::class.java.isAssignableFrom(raw) && supports(type)) {
            val result = collection(raw)
            val element = argument(type, Iterable::class.java, 0)
            for (item in value as List<*>) {
                result.add(decode(element, item, fallback))
            }
            return result
        }
        if (Map::class.java.isAssignableFrom(raw) && supports(type)) {
            val defaultMap: MutableMap<Any?, Any?> =
                if (SortedMap::class.java.isAssignableFrom(raw)) TreeMap<Any?, Any?>()
                else LinkedHashMap<Any?, Any?>()
            val result: MutableMap<Any?, Any?> = container(raw, defaultMap)
            for (e in objectValue(value, type).entries) {
                result[decode(argument(type, Map::class.java, 0), e.key, fallback)] =
                    decode(argument(type, Map::class.java, 1), e.value, fallback)
            }
            return result
        }
        val constructor = CONSTRUCTORS.get(raw).orElse(null)
        if (constructor != null) {
            val fields = objectValue(value, type)
            val args = arrayOfNulls<Any>(constructor.names.size)
            for (i in args.indices) {
                args[i] = decode(constructor.type(type!!, i), fields[constructor.names[i]], fallback)
            }
            try {
                return constructor.ctor.newInstance(*args)
            } catch (ex: ReflectiveOperationException) {
                throw IllegalArgumentException("Cannot construct $type", ex)
            }
        }
        return fallback.apply(type, value)
    }

    private fun writeDto(dto: DtoJsonBinding, value: Any, fallback: Conversion): Any? {
        val fields = LinkedHashMap<String, Any?>()
        var binding = dto
        val root = if (binding.polymorphicRoot != null)
            DtoJsonBinding.find(binding.polymorphicRoot!!) else binding
        if (root != null) {
            val discriminator = root.discriminator
            if (discriminator != null) {
                var tag = root.getDiscriminatorValue(value.javaClass)
                if (tag == null) {
                    if (value.javaClass != root.defaultSubtype) {
                        throw IllegalArgumentException("Unknown DTO subtype ${value.javaClass.name}")
                    }
                    val className = value.javaClass.name
                    tag = className.substring(className.lastIndexOf('.') + 1)
                }
                // A projected discriminator below can supply the original value of a default branch.
                fields[discriminator] = tag
                binding = DtoJsonBinding.find(value.javaClass)!!
            }
        }
        for (prop in binding.properties) {
            if (prop.writeToJson() && prop.isLoaded(value)) {
                fields[prop.name] = JsonFormats.encode(
                    prop.format,
                    prop.type,
                    prop.get(value),
                    fallback
                )
            }
        }
        return fields
    }

    private fun writeImmutable(spi: ImmutableSpi, fallback: Conversion): Any? {
        val fields = LinkedHashMap<String, Any?>()
        for (prop in ORDERED_PROPS.get(spi.__type().javaClass)) {
            if (ignored(prop) || !spi.__isVisible(prop.id) || !spi.__isLoaded(prop.id)) {
                continue
            }
            var item = spi.__get(prop.id)
            val converter = prop.converterMetadata
            if (item != null && converter != null) {
                item = converter.getConverter<Any?, Any?>().output(item)
            }
            fields[prop.name] = JsonFormats.encode(
                prop.getAnnotation(JsonFormat::class.java),
                if (converter != null) converter.targetType else prop.genericType,
                item,
                fallback
            )
        }
        return fields
    }

    private fun readDto(
        dto: DtoJsonBinding,
        type: Type?,
        fields: Map<Any?, Any?>,
        fallback: Conversion
    ): Any? {
        var binding = dto
        val discriminator = binding.discriminator
        if (discriminator != null) {
            val tag = fields[discriminator]
            var subtype: Class<*>? = if (tag is String) binding.getSubtype(tag) else null
            if (subtype == null) {
                subtype = binding.defaultSubtype
            }
            if (subtype == null) {
                throw IllegalArgumentException(
                    "Invalid or missing discriminator $discriminator for $type"
                )
            }
            binding = DtoJsonBinding.find(subtype)!!
        }
        val args = LinkedHashMap<String, Any?>()
        for (prop in binding.properties) {
            if (prop.readFromJson() && fields.containsKey(prop.name)) {
                try {
                    args[prop.name] = JsonFormats.decode(
                        prop.format,
                        prop.type,
                        fields[prop.name],
                        fallback
                    )
                } catch (ex: RuntimeException) {
                    throw IllegalArgumentException(
                        "Cannot read property $type.${prop.name}",
                        ex
                    )
                }
            }
        }
        return binding.create(args)
    }

    private fun readImmutable(
        model: ImmutableType,
        fields: Map<Any?, Any?>,
        fallback: Conversion
    ): Any? {
        val actual = actualType(model, fields)
        return Internal.produce(actual, null) { draft ->
            val spi = draft as DraftSpi
            for (e in fields.entries) {
                val prop = (e.key as? String)?.let { actual.props[it] }
                if (prop == null || ignored(prop) || (!prop.isMutable && !prop.isDiscriminator)) {
                    continue
                }
                if (e.value == null && !prop.isNullable) {
                    continue
                }
                val converter = prop.converterMetadata
                val item = JsonFormats.decode(
                    prop.getAnnotation(JsonFormat::class.java),
                    if (converter != null) converter.targetType else prop.genericType,
                    e.value,
                    fallback
                )
                spi.__set(
                    prop.id,
                    if (item != null && converter != null)
                        converter.getConverter<Any?, Any?>().input(item)
                    else item
                )
                spi.__show(prop.id, true)
            }
            for (prop in actual.props.values) {
                if (!fields.containsKey(prop.name) && spi.__isLoaded(prop.id)) {
                    spi.__show(prop.id, false)
                }
            }
        }
    }

    private fun ignored(prop: ImmutableProp): Boolean {
        val ignore = prop.getAnnotation(JsonIgnore::class.java)
        return ignore != null && ignore.value
    }

    @Suppress("UNCHECKED_CAST")
    private fun objectValue(value: Any?, type: Type?): Map<Any?, Any?> {
        if (value !is Map<*, *>) {
            throw IllegalArgumentException("Expected a JSON object for $type")
        }
        return value as Map<Any?, Any?>
    }

    private fun actualType(type: ImmutableType, fields: Map<Any?, Any?>): ImmutableType {
        val info: InheritanceInfo = type.inheritanceInfo ?: return type
        val key = info.discriminatorProp.name
        if (!fields.containsKey(key) && type.isInstantiable) {
            return type
        }
        val tag = fields[key]
        val actual = if (tag != null) {
            val discriminator = info.discriminatorValue(tag.toString())
            if (discriminator != null) info.getDiscriminatorTypeMap(type)[discriminator] else null
        } else {
            null
        }
        if (actual == null) {
            throw IllegalArgumentException("Invalid or missing discriminator $key for $type")
        }
        return actual
    }

    private fun collection(raw: Class<*>): MutableCollection<Any?> {
        val result: MutableCollection<Any?> = when {
            SortedSet::class.java.isAssignableFrom(raw) -> TreeSet()
            Set::class.java.isAssignableFrom(raw) -> LinkedHashSet()
            Queue::class.java.isAssignableFrom(raw) -> LinkedList()
            else -> ArrayList()
        }
        return container(raw, result)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> container(raw: Class<*>, defaultValue: T): T {
        if (raw.isInstance(defaultValue)) {
            return defaultValue
        }
        try {
            return raw.getConstructor().newInstance() as T
        } catch (ex: ReflectiveOperationException) {
            throw IllegalArgumentException(
                "Cannot construct JSON container of type ${raw.name}",
                ex
            )
        }
    }

    private fun argument(type: Type?, parent: Class<*>, index: Int): Type {
        if (type !is ParameterizedType) {
            return Any::class.java
        }
        return Generics.getTypeArguments(type, parent)[index]
    }

    private fun componentType(type: Type?): Type {
        if (type is GenericArrayType) {
            return type.genericComponentType
        }
        val raw = rawType(type)
        return if (raw.isArray) raw.componentType!! else Any::class.java
    }

    private val ORDERED_PROPS = object : ClassValue<List<ImmutableProp>>() {
        override fun computeValue(type: Class<*>): List<ImmutableProp> {
            val props = ArrayList<ImmutableProp>(ImmutableType.get(type).props.values)
            props.sortBy { it.id.asIndex() }
            return props
        }
    }

    private val CONSTRUCTORS = object : ClassValue<Optional<ConstructorBinding>>() {
        override fun computeValue(type: Class<*>): Optional<ConstructorBinding> {
            if (type.name.startsWith("org.babyfish.jimmer.")) {
                for (ctor in type.constructors) {
                    val annotation = ctor.getAnnotation(ConstructorProperties::class.java)
                    if (annotation != null) {
                        return Optional.of(ConstructorBinding(ctor, annotation.value))
                    }
                }
            }
            return Optional.empty()
        }
    }

    private class ConstructorBinding(
        val ctor: Constructor<*>,
        val names: Array<String>
    ) {

        val getters: Array<Method>

        init {
            if (!Modifier.isPublic(ctor.declaringClass.modifiers)) {
                ctor.isAccessible = true
            }
            getters = Array(names.size) { i ->
                val suffix = names[i][0].uppercaseChar().toString() + names[i].substring(1)
                try {
                    val method = try {
                        ctor.declaringClass.getMethod("get$suffix")
                    } catch (ex: NoSuchMethodException) {
                        ctor.declaringClass.getMethod("is$suffix")
                    }
                    if (!Modifier.isPublic(method.declaringClass.modifiers)) {
                        method.isAccessible = true
                    }
                    method
                } catch (ex: NoSuchMethodException) {
                    throw IllegalArgumentException("Missing getter for ${names[i]} of $ctor", ex)
                }
            }
        }

        fun type(owner: Type, index: Int): Type =
            Generics.resolve(ctor.genericParameterTypes[index], owner, ctor.declaringClass)

        fun get(value: Any?, index: Int): Any? {
            try {
                return getters[index].invoke(value)
            } catch (ex: ReflectiveOperationException) {
                throw IllegalArgumentException("Cannot read ${getters[index]}", ex)
            }
        }
    }
}
