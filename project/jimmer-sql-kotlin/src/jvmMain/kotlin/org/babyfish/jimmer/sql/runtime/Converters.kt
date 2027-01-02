package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import java.math.BigDecimal
import java.math.BigInteger
import java.sql.Time
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Date

object Converters {

    private val OFFSET: ZoneOffset = OffsetDateTime.now().offset

    @JvmStatic
    fun tryConvert(value: Any?, expectedType: Class<*>): Any? {
        if (value == null || value.javaClass == expectedType) {
            return value
        }
        if (value is Number) {
            val num = value
            if (expectedType == Boolean::class.javaPrimitiveType || expectedType == Boolean::class.javaObjectType) {
                return num.toInt() != 0
            }
            if (expectedType == Byte::class.javaPrimitiveType || expectedType == Byte::class.javaObjectType) {
                return num.toByte()
            }
            if (expectedType == Short::class.javaPrimitiveType || expectedType == Short::class.javaObjectType) {
                return num.toShort()
            }
            if (expectedType == Int::class.javaPrimitiveType || expectedType == Int::class.javaObjectType) {
                return num.toInt()
            }
            if (expectedType == Long::class.javaPrimitiveType || expectedType == Long::class.javaObjectType) {
                return num.toLong()
            }
            if (expectedType == Float::class.javaPrimitiveType || expectedType == Float::class.javaObjectType) {
                return num.toFloat()
            }
            if (expectedType == Double::class.javaPrimitiveType || expectedType == Double::class.javaObjectType) {
                return num.toDouble()
            }
            if (expectedType == BigInteger::class.java) {
                if (value is BigDecimal) {
                    return value.toBigInteger()
                }
                return BigInteger.valueOf((value as Number).toLong())
            }
            if (expectedType == BigDecimal::class.java) {
                if (value is BigInteger) {
                    return BigDecimal(value.toString())
                }
                if (value is Double || value is Float) {
                    return BigDecimal.valueOf((value as Number).toLong())
                }
                return BigDecimal.valueOf(num.toDouble())
            }
        }
        if (value is Boolean && expectedType == Boolean::class.javaPrimitiveType) {
            return value
        }
        if (value is String && (expectedType == Char::class.javaPrimitiveType || expectedType == Char::class.javaObjectType)) {
            return value[0]
        }
        if (value is ImmutableSpi && value.__type() === ImmutableType.get(expectedType)) {
            return value
        }
        if (value is Instant) {
            return tryConvertInstant(value, expectedType)
        }
        if (value is java.sql.Date) {
            return tryConvertInstant(Instant.ofEpochMilli(value.time), expectedType)
        }
        if (value is java.sql.Time) {
            return tryConvertInstant(Instant.ofEpochMilli(value.time), expectedType)
        }
        if (value is Timestamp) {
            return tryConvertInstant(value.toInstant(), expectedType)
        }
        if (value is Date) {
            return tryConvertInstant(value.toInstant(), expectedType)
        }
        if (value is LocalDate) {
            return tryConvertInstant(value.atTime(LocalTime.MIN).toInstant(OFFSET), expectedType)
        }
        if (value is LocalTime) {
            return tryConvertInstant(value.atDate(LocalDate.EPOCH).toInstant(OFFSET), expectedType)
        }
        if (value is LocalDateTime) {
            return tryConvertInstant(value.toInstant(OFFSET), expectedType)
        }
        if (value is OffsetDateTime) {
            return tryConvertInstant(value.toInstant(), expectedType)
        }
        if (value is ZonedDateTime) {
            return tryConvertInstant(value.toInstant(), expectedType)
        }
        return null
    }

    private fun tryConvertInstant(instant: Instant, expectedType: Class<*>): Any? {
        if (expectedType == Instant::class.java) {
            return instant
        }
        if (expectedType == Date::class.java) {
            return Date(instant.toEpochMilli())
        }
        if (expectedType == java.sql.Date::class.java) {
            return java.sql.Date(instant.toEpochMilli())
        }
        if (expectedType == Time::class.java) {
            return Time(instant.toEpochMilli())
        }
        if (expectedType == Timestamp::class.java) {
            return Timestamp(instant.toEpochMilli())
        }
        if (expectedType == LocalDate::class.java) {
            return instant.atZone(ZoneId.systemDefault()).toLocalDate()
        }
        if (expectedType == LocalTime::class.java) {
            return instant.atZone(ZoneId.systemDefault()).toLocalTime()
        }
        if (expectedType == LocalDateTime::class.java) {
            return instant.atZone(ZoneId.systemDefault()).toLocalDateTime()
        }
        if (expectedType == OffsetDateTime::class.java) {
            return instant.atZone(ZoneId.systemDefault()).toOffsetDateTime()
        }
        if (expectedType == ZonedDateTime::class.java) {
            return instant.atZone(ZoneId.systemDefault()).toOffsetDateTime().toZonedDateTime()
        }
        return null
    }
}
