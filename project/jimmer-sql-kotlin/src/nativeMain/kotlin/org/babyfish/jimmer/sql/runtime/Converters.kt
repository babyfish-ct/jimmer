@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.compat.PlatformUuid
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformDate

object Converters {

    fun tryConvert(value: Any?, expectedType: PlatformClass<*>): Any? {
        if (value == null) return null
        val expected = expectedType.kClass ?: return null
        if (value::class == expected) return value
        if (value is Long && expected == PlatformDate::class) {
            return PlatformDate(value)
        }
        if (value is Number) {
            return when (expected.simpleName) {
                "Boolean" -> value.toInt() != 0
                "Byte" -> value.toByte()
                "Short" -> value.toShort()
                "Int" -> value.toInt()
                "Long" -> value.toLong()
                "Float" -> value.toFloat()
                "Double" -> value.toDouble()
                else -> null
            }
        }
        if (value is Boolean) {
            return when (expected.simpleName) {
                "Boolean" -> value
                else -> null
            }
        }
        if (value is String) {
            if (expected.simpleName == "Char") {
                return value.firstOrNull()
            }
            if (expected.simpleName == "String") return value
            return null
        }
        if (value is Enum<*>) {
            if (expected.simpleName == "String") return value.name
            return null
        }
        if (value is PlatformUuid) {
            if (expected == String::class) {
                return value.toString()
            }
            return null
        }
        if (value is PlatformDate) {
            if (expected == Long::class) {
                return value.getTime()
            }
            if (expected == String::class) {
                return value.toString()
            }
            return null
        }
        if (value is ImmutableSpi) {
            val expectedType = ImmutableType.tryGet(expected)
            if (expectedType === value.__type()) return value
        }
        return null
    }
}
