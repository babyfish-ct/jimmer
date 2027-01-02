package org.babyfish.jimmer

import org.babyfish.jimmer.json.JimmerJson
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import kotlin.reflect.KClass

object ImmutableObjects {

    @Suppress("UNCHECKED_CAST")
    private fun <T> unsafeCast(value: Any?): T = value as T

    fun isLoaded(immutable: Any?, prop: String): Boolean {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        }
        return immutable.__isLoaded(prop)
    }

    fun isLoaded(immutable: Any?, prop: org.babyfish.jimmer.meta.PropId): Boolean {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        }
        return immutable.__isLoaded(prop)
    }

    fun isLoaded(immutable: Any?, prop: ImmutableProp): Boolean =
        isLoaded(immutable, prop.id)

    fun toString(immutable: Any?): String =
        JimmerJson.serializeJson(toJsonValue(immutable))

    fun <I : Any> fromString(type: KClass<I>, json: String): I {
        val raw = JimmerJson.parseJson(json)
        @Suppress("UNCHECKED_CAST")
        return fromJsonValue(type, raw) as I
    }

    fun isLoaded(immutable: Any?, prop: TypedProp<*, *>): Boolean =
        isLoaded(immutable, prop.unwrap().id)

    fun isLoadedChain(immutable: Any?, vararg propIds: PropId): Boolean {
        var spi: ImmutableSpi? = immutable as? ImmutableSpi
        val parentCount = propIds.size - 1
        if (parentCount == -1) return true
        for (i in 0 until parentCount) {
            val current = spi ?: return true
            val propId = propIds[i]
            if (!current.__isLoaded(propId)) return false
            val value = current.__get(propId)
            if (value is ImmutableSpi) {
                spi = value
            } else if (current.__type().getProp(propId).let { it.category == ImmutablePropCategory.REFERENCE_LIST }) {
                val list = value as List<Any?>
                val itemPropIds = propIds.copyOfRange(i + 1, propIds.size)
                for (item in list) {
                    if (!isLoadedChain(item, *itemPropIds)) return false
                }
                return true
            } else if (value != null) {
                throw IllegalArgumentException(
                    "The properties[$i] \"${current.__type().getProp(propId)}\" is neither association nor embedded property"
                )
            }
        }
        return spi == null || spi.__isLoaded(propIds[parentCount])
    }

    fun get(immutable: Any?, prop: PropId): Any {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        }
        return unsafeCast(immutable.__get(prop))
    }

    fun get(immutable: Any?, prop: String): Any {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        }
        return unsafeCast(immutable.__get(prop))
    }

    fun get(immutable: Any?, prop: ImmutableProp): Any = get(immutable, prop.id)

    @Suppress("UNCHECKED_CAST")
    fun <T, X> get(immutable: T, prop: TypedProp<T, X>): X =
        get(immutable, prop.unwrap().id) as X

    fun getDiscriminator(immutable: Any): Any? {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The argument is not immutable object created by jimmer")
        }
        return null
    }

    fun isIdOnly(immutable: Any?): Boolean {
        if (immutable == null) return false
        val spi = immutable as? ImmutableSpi
            ?: throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        val type = spi.__type()
        for (prop in type.props.values) {
            if (prop.isId) {
                if (!spi.__isLoaded(prop.id)) return false
            } else if (spi.__isLoaded(prop.id)) {
                return false
            }
        }
        return true
    }

    fun <T : Any> makeIdOnly(type: KClass<T>, id: Any?): T? =
        makeIdOnly(ImmutableType.get(type), id)

    @Suppress("UNCHECKED_CAST")
    fun <T> makeIdOnly(type: ImmutableType, id: Any?): T? {
        if (id == null) return null
        val idProp = type.idProp
        return Internal.produce(
            type,
            null,
            true,
            DraftConsumer<Any> { draft ->
                (draft as DraftSpi).__set(idProp.id, id)
            }
        ) as T
    }

    fun isLonely(immutable: Any?): Boolean {
        val spi = immutable as? ImmutableSpi
            ?: throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        val type = spi.__type()
        for (prop in type.props.values) {
            if (!(prop.category == ImmutablePropCategory.REFERENCE || prop.category == ImmutablePropCategory.REFERENCE_LIST) ||
                !spi.__isLoaded(prop.id)
            ) continue
            if (prop.category == ImmutablePropCategory.REFERENCE_LIST) return false
            val target = spi.__get(prop.id) as ImmutableSpi?
            if (target != null && !isIdOnly(target)) return false
        }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> toLonely(immutable: T): T {
        if (immutable == null) return immutable
        val spi = immutable as ImmutableSpi
        val type = spi.__type()
        return Internal.produce(
            type,
            immutable,
            DraftConsumer<Any> { draft ->
                val draftSpi = draft as DraftSpi
                for (prop in type.props.values) {
                    val propId = prop.id
                    if (spi.__isLoaded(propId) && (prop.category == ImmutablePropCategory.REFERENCE || prop.category == ImmutablePropCategory.REFERENCE_LIST)) {
                        if (prop.category == ImmutablePropCategory.REFERENCE) {
                            val target = spi.__get(propId) as ImmutableSpi?
                            if (target != null) {
                                val targetType = prop.targetType
                                val targetIdPropId = targetType.idProp.id
                                if (!target.__isLoaded(targetIdPropId)) {
                                    draftSpi.__unload(propId)
                                } else if (!isIdOnly(target)) {
                                    draftSpi.__set(propId, makeIdOnly<Any?>(targetType, target.__get(targetIdPropId)))
                                }
                            }
                        } else {
                            draftSpi.__unload(propId)
                        }
                    }
                }
            }
        ) as T
    }

    fun <T> toIdOnly(immutables: Iterable<T>): Collection<T> {
        if (immutables is Set<*>) return toIdOnly(immutables as Set<T>)
        val result = ArrayList<T>()
        for (immutable in immutables) result.add(toIdOnlySingle(immutable) as T)
        return result
    }

    fun <T> toIdOnly(immutables: Set<T>): Set<T> {
        val result = linkedSetOf<T>()
        for (immutable in immutables) result.add(toIdOnlySingle(immutable) as T)
        return result
    }

    fun <T> toIdOnly(immutables: List<T>): List<T> {
        val result = ArrayList<T>(immutables.size)
        for (immutable in immutables) result.add(toIdOnlySingle(immutable) as T)
        return result
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> toIdOnly(immutable: T): T = toIdOnlySingle(immutable) as T

    private fun toIdOnlySingle(immutable: Any?): Any? {
        if (immutable == null) return null
        val spi = immutable as ImmutableSpi
        val type = spi.__type()
        val idProp = type.idProp
        if (!spi.__isLoaded(idProp.id)) {
            throw IllegalArgumentException("Cannot convert \"$type\" to id only object because its id property \"$idProp\" is not loaded")
        }
        return makeIdOnly<Any?>(type, spi.__get(idProp.id))
    }

    fun toString(immutable: Any?, jsonCodec: JsonCodec): String = toString(immutable)

    fun <I : Any> fromString(type: KClass<I>, json: String, jsonCodec: JsonCodec): I =
        fromString(type, json)

    @Suppress("UNCHECKED_CAST")
    fun <I> merge(vararg parts: I): I {
        val spis = ArrayList<ImmutableSpi>()
        for (part in parts) {
            if (part == null) continue
            if (part !is ImmutableSpi) {
                throw IllegalArgumentException("Each element of `parts` must be immutable object")
            }
            if (spis.isNotEmpty() && spis[0].__type() != part.__type()) {
                throw IllegalArgumentException("All element of `parts` must belong to same type")
            }
            spis.add(part)
        }
        if (spis.size == 1) return spis[0] as I
        return Internal.produce(
            spis[0].__type(),
            null,
            DraftConsumer<Any> { draft ->
                val target = draft as DraftSpi
                for (spi in spis) {
                    for (prop in spi.__type().props.values) {
                        if (spi.__isLoaded(prop.id)) {
                            target.__set(prop.id, spi.__get(prop.id))
                        }
                    }
                }
            }
        ) as I
    }

    @Suppress("UNCHECKED_CAST")
    fun <I> deepClone(immutable: I): I {
        if (immutable == null) return immutable
        val spi = immutable as ImmutableSpi
        return deepClone(spi.__type(), immutable) as I
    }

    private fun deepClone(type: ImmutableType, immutable: Any?): Any? {
        val from = immutable as ImmutableSpi
        return Internal.produce(
            type,
            null,
            DraftConsumer<Any> { draft ->
                val to = draft as DraftSpi
                for (prop in type.props.values) {
                    val propId = prop.id
                    if (!from.__isLoaded(propId)) continue
                    when (prop.category) {
                        ImmutablePropCategory.REFERENCE_LIST -> {
                            val targetType = prop.targetType
                            val targets = from.__get(propId) as List<Any?>
                            val cloned = ArrayList<Any?>(targets.size)
                            for (target in targets) cloned.add(deepClone(targetType, target))
                            to.__set(propId, cloned)
                        }
                        ImmutablePropCategory.REFERENCE -> {
                            val target = from.__get(propId)
                            if (target != null) to.__set(propId, deepClone(prop.targetType, target))
                        }
                        else -> to.__set(propId, from.__get(propId))
                    }
                }
            }
        )
    }

    fun isLogicalDeleted(o: Any?): Boolean {
        val spi = o as? ImmutableSpi ?: return false
        val prop = spi.__type().logicalDeletedProp ?: return false
        if (!spi.__isLoaded(prop.id)) return false
        val value = spi.__get(prop.id)
        return when (prop.elementClass.simpleName) {
            "Boolean" -> value == true
            "Long" -> value != 0L
            "Int" -> value != 0
            "Short" -> value != 0.toShort()
            else -> {
                val initial = prop.enumValues?.firstOrNull()
                value != null && value != initial
            }
        }
    }

    fun <T> emptyStringToNull(s: Set<T>): Set<T> {
        val result = linkedSetOf<T>()
        for (e in s) result.add(emptyStringToNullImpl(e))
        return result
    }

    fun <T> emptyStringToNull(c: Collection<T>): List<T> {
        val result = ArrayList<T>(c.size)
        for (e in c) result.add(emptyStringToNullImpl(e))
        return result
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> emptyStringToNull(o: T): T {
        if (o is Set<*>) return emptyStringToNull(o as Set<T>) as T
        if (o is Collection<*>) return emptyStringToNull(o as Collection<T>) as T
        return emptyStringToNullImpl(o)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> emptyStringToNullImpl(o: T): T {
        if (o !is ImmutableSpi) return o
        val spi = o
        return Internal.produce(
            spi.__type(),
            o,
            DraftConsumer<Any> { draft ->
                val draftSpi = draft as DraftSpi
                for (prop in spi.__type().props.values) {
                    if (!prop.isNullable) continue
                    val propId = prop.id
                    if (!spi.__isLoaded(propId)) continue
                    if (prop.elementClass.simpleName == "String") {
                        if (spi.__get(propId) == "") draftSpi.__set(propId, null)
                    } else if (prop.category == ImmutablePropCategory.REFERENCE || prop.category == ImmutablePropCategory.REFERENCE_LIST) {
                        val value = spi.__get(propId)
                        if (value == null) continue
                        if (value is Collection<*>) {
                            draftSpi.__set(propId, emptyStringToNullImpl(value))
                        } else {
                            draftSpi.__set(propId, emptyStringToNullImpl(value))
                        }
                    }
                }
            }
        ) as T
    }

    private fun toJsonValue(value: Any?): Any? = when (value) {
        null -> null
        is ImmutableSpi -> {
            val type = value.__type()
            val result = LinkedHashMap<String, Any?>()
            for (prop in type.props.values) {
                if (value.__isVisible(prop.id) && value.__isLoaded(prop.id)) {
                    val raw = value.__get(prop.id)
                    result[prop.name] = toJsonValue(applyConverterOutput(prop.converter, raw))
                }
            }
            result
        }
        is List<*> -> value.map(::toJsonValue)
        is Array<*> -> value.map(::toJsonValue)
        is LongArray -> value.map { it }
        is IntArray -> value.map { it }
        is BooleanArray -> value.map { it }
        is ByteArray -> value.map { it }
        is ShortArray -> value.map { it }
        is FloatArray -> value.map { it }
        is DoubleArray -> value.map { it }
        is CharArray -> value.map { it.toString() }
        is Map<*, *> -> value.entries.associate { it.key.toString() to toJsonValue(it.value) }
        else -> value
    }

    private fun fromJsonValue(type: KClass<*>, raw: Any?): Any? {
        if (raw == null) return null
        val immutableType = ImmutableType.tryGet(type)
        if (immutableType != null) {
            val map = raw as? Map<*, *>
                ?: throw IllegalArgumentException("Expected object for ${type.simpleName}")
            val consumer = DraftConsumer<DraftSpi> { draft ->
                for ((name, value) in map) {
                    val prop = immutableType.getProp(name.toString())
                    draft.__set(prop.id, convertValue(prop, value))
                }
            }
            return Internal.produce(immutableType, null, true, consumer)
        }
        return convertValue(null, raw, type)
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyConverterOutput(converter: Converter<*, *>?, value: Any?): Any? {
        if (converter == null || value == null) return value
        return (converter as Converter<Any?, Any?>).output(value)
    }

    @Suppress("UNCHECKED_CAST")
    private fun applyConverterInput(converter: Converter<*, *>?, value: Any?): Any? {
        if (converter == null || value == null) return value
        return (converter as Converter<Any?, Any?>).input(value)
    }

    private fun convertValue(prop: ImmutableProp?, raw: Any?): Any? {
        if (raw == null) return null
        if (prop == null) return raw
        val converted = applyConverterInput(prop.converter, raw)
        if (prop.converter != null) return converted
        when (prop.category) {
            org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST -> {
                val list = raw as? List<*>
                    ?: throw IllegalArgumentException("Expected list for ${prop.name}")
                return list.map { fromJsonValue(prop.elementClass, it) }
            }
            org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE -> {
                return fromJsonValue(prop.elementClass, raw)
            }
            org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR_LIST -> {
                val list = raw as? List<*>
                    ?: throw IllegalArgumentException("Expected list for ${prop.name}")
                return list.map { convertValue(null, it, prop.elementClass) }
            }
            else -> {
                return convertValue(null, raw, prop.elementClass)
            }
        }
    }

    private fun convertValue(prop: ImmutableProp?, raw: Any?, type: KClass<*>): Any? {
        if (raw == null) return null
        return when (type.simpleName) {
            "Long" -> (raw as Number).toLong()
            "Int" -> (raw as Number).toInt()
            "Short" -> (raw as Number).toShort()
            "Byte" -> (raw as Number).toByte()
            "Double" -> (raw as Number).toDouble()
            "Float" -> (raw as Number).toFloat()
            "Boolean" -> raw as Boolean
            "String" -> raw.toString()
            "Char" -> raw.toString().firstOrNull() ?: Char.MIN_VALUE
            "List" -> raw
            "LongArray" -> (raw as List<*>).map { (it as Number).toLong() }.toLongArray()
            "IntArray" -> (raw as List<*>).map { (it as Number).toInt() }.toIntArray()
            "Array" -> (raw as List<*>).map { item ->
                when (item) {
                    is List<*> -> item.map { (it as Number).toLong() }.toLongArray()
                    else -> item
                }
            }.toTypedArray()
            else -> raw
        }
    }
}
