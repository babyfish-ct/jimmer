package org.babyfish.jimmer.json

import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.math.BigDecimal
import java.util.HashMap
import java.util.Optional

class EnumJson private constructor(
    private val type: Class<*>,
    accessor: Method
) {

    private val numeric: Boolean = accessor.returnType != String::class.java

    private val constants = HashMap<Any, Enum<*>>()

    private val values = HashMap<Enum<*>, Any>()

    init {
        if (!Modifier.isPublic(type.modifiers)) {
            accessor.isAccessible = true
        }
        for (constant in type.enumConstants.orEmpty()) {
            val enumConstant = constant as Enum<*>
            val value: Any? = try {
                accessor.invoke(enumConstant)
            } catch (ex: ReflectiveOperationException) {
                throw IllegalArgumentException("Cannot read @JsonValue from ${type.name}", ex)
            }
            if (value == null) {
                throw IllegalArgumentException("Null @JsonValue on ${type.name}.${enumConstant.name}")
            }
            val key: Any = if (numeric) (value as Number).toLong() else value
            if (constants.put(key, enumConstant) != null) {
                throw IllegalArgumentException("Duplicate @JsonValue $value on ${type.name}")
            }
            values[enumConstant] = value
        }
    }

    fun encode(constant: Enum<*>): Any? {
        if (constant.declaringJavaClass !== type) {
            throw IllegalArgumentException("Expected an enum constant of ${type.name}")
        }
        return values[constant]
    }

    fun decode(value: Any?): Enum<*> {
        var key: Any? = value
        if (numeric && value is Number) {
            try {
                key = BigDecimal(value.toString()).longValueExact()
            } catch (ex: NumberFormatException) {
                throw IllegalArgumentException("Invalid @JsonValue $value for ${type.name}", ex)
            } catch (ex: ArithmeticException) {
                throw IllegalArgumentException("Invalid @JsonValue $value for ${type.name}", ex)
            }
        }
        val constant = constants[key]
        if (constant == null) {
            throw IllegalArgumentException("Unknown @JsonValue $value for ${type.name}")
        }
        return constant
    }

    companion object {

        private val CACHE = object : ClassValue<Optional<EnumJson>>() {
            override fun computeValue(type: Class<*>): Optional<EnumJson> {
                var accessor: Method? = null
                for (method in type.declaredMethods) {
                    if (method.isBridge || method.isSynthetic || !method.isAnnotationPresent(JsonValue::class.java)) {
                        continue
                    }
                    if (accessor != null) {
                        throw IllegalArgumentException("Multiple @JsonValue methods on ${type.name}")
                    }
                    val result = method.returnType
                    if (!Modifier.isPublic(method.modifiers) || Modifier.isStatic(method.modifiers) ||
                        method.parameterCount != 0 || (result != String::class.java && !isIntegral(result))
                    ) {
                        throw IllegalArgumentException("Invalid @JsonValue method $method")
                    }
                    accessor = method
                }
                return if (accessor == null) Optional.empty() else Optional.of(EnumJson(type, accessor))
            }
        }

        /** Returns the scalar mapping of an enum, or null if the type has none. */
        @JvmStatic
        fun find(type: Class<*>): EnumJson? {
            if (type.isEnum) {
                return CACHE.get(type).orElse(null)
            }
            val parent = type.superclass
            return if (parent != null && parent.isEnum) CACHE.get(parent).orElse(null) else null
        }

        private fun isIntegral(type: Class<*>): Boolean =
            type == Byte::class.java || type == Byte::class.javaObjectType ||
                type == Short::class.java || type == Short::class.javaObjectType ||
                type == Int::class.java || type == Int::class.javaObjectType ||
                type == Long::class.java || type == Long::class.javaObjectType
    }
}
