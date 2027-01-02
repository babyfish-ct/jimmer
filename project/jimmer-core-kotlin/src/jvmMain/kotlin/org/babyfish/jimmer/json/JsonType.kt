package org.babyfish.jimmer.json

import java.lang.reflect.Type

/** A declared Java type, including type arguments when present. */
class JsonType<T> private constructor(type: Type?) {

    val type: Type = type ?: throw NullPointerException("type cannot be null")

    companion object {

        @JvmStatic
        fun <T> of(type: Class<T>): JsonType<T> = JsonType<T>(type)

        @JvmStatic
        fun of(type: Type): JsonType<*> = JsonType<Any?>(type)

        @JvmStatic
        fun <T> listOf(elementType: JsonType<T>): JsonType<List<T>> =
            JsonType<List<T>>(JsonTypeFactory.constructListType(elementType.type))

        @JvmStatic
        fun <K, V> mapOf(keyType: JsonType<K>, valueType: JsonType<V>): JsonType<Map<K, V>> =
            JsonType<Map<K, V>>(JsonTypeFactory.constructMapType(keyType.type, valueType.type))
    }
}
