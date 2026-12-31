package org.babyfish.jimmer.json

import java.lang.reflect.Type
import java.math.BigDecimal
import java.math.BigInteger
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.TimeZone

internal object JsonFormats {

    @JvmStatic
    fun encode(format: JsonFormat?, type: Type?, value: Any?, fallback: ModelJson.Conversion): Any? {
        if (format != null && value != null) {
            if (format.shape == JsonFormat.Shape.STRING && value is Number) {
                return value.toString()
            }
            val pattern = format.pattern
            if (pattern.isNotEmpty()) {
                if (value is Date) {
                    return dateFormat(pattern).format(value)
                }
                if (value is LocalDate) {
                    return value.format(DateTimeFormatter.ofPattern(pattern))
                }
                if (value is LocalDateTime) {
                    return value.format(DateTimeFormatter.ofPattern(pattern))
                }
            }
        }
        return ModelJson.encode(type, value, fallback)
    }

    @JvmStatic
    fun decode(format: JsonFormat?, type: Type?, value: Any?, fallback: ModelJson.Conversion): Any? {
        if (format != null && value is String) {
            val text = value
            if (format.shape == JsonFormat.Shape.STRING) {
                when (type) {
                    Byte::class.java, Byte::class.javaObjectType -> return text.toByte()
                    Short::class.java, Short::class.javaObjectType -> return text.toShort()
                    Int::class.java, Int::class.javaObjectType -> return text.toInt()
                    Long::class.java, Long::class.javaObjectType -> return text.toLong()
                    Float::class.java, Float::class.javaObjectType -> return text.toFloat()
                    Double::class.java, Double::class.javaObjectType -> return text.toDouble()
                    BigInteger::class.java -> return BigInteger(text)
                    BigDecimal::class.java -> return BigDecimal(text)
                }
            }
            val pattern = format.pattern
            if (pattern.isNotEmpty()) {
                if (type == Date::class.java) {
                    val position = ParsePosition(0)
                    val result = dateFormat(pattern).parse(text, position)
                    if (result == null || position.index != text.length) {
                        throw IllegalArgumentException("Invalid date \"$text\" for pattern \"$pattern\"")
                    }
                    return result
                }
                if (type == LocalDate::class.java) {
                    return LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern))
                }
                if (type == LocalDateTime::class.java) {
                    return LocalDateTime.parse(text, DateTimeFormatter.ofPattern(pattern))
                }
            }
        }
        return ModelJson.decode(type, value, fallback)
    }

    private fun dateFormat(pattern: String): SimpleDateFormat =
        SimpleDateFormat(pattern).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}
