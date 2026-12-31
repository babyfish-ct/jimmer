package org.babyfish.jimmer.json

import java.lang.reflect.Type
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Objects
import java.util.UUID

/** A JSON value. A missing child returns null, while an explicit JSON null is a node. */
actual interface Node {

    enum class Kind { NULL, BOOLEAN, NUMBER, STRING, ARRAY, OBJECT }

    fun kind(): Kind

    fun size(): Int

    fun get(index: Int): Node?

    fun get(fieldName: String): Node?

    fun fieldsIterator(): Iterator<Map.Entry<String, Node>>

    fun isNull(): Boolean = kind() == Kind.NULL

    /** Returns a Java scalar, or a tree of maps and lists. */
    fun toJavaValue(): Any?

    fun canCastTo(type: Class<*>?): Boolean =
        type == String::class.java || type == UUID::class.java ||
            type == Boolean::class.java || type == Boolean::class.javaObjectType ||
            type == Char::class.java || type == Char::class.javaObjectType ||
            type == Byte::class.java || type == Byte::class.javaObjectType ||
            type == Short::class.java || type == Short::class.javaObjectType ||
            type == Int::class.java || type == Int::class.javaObjectType ||
            type == Long::class.java || type == Long::class.javaObjectType ||
            type == Float::class.java || type == Float::class.javaObjectType ||
            type == Double::class.java || type == Double::class.javaObjectType ||
            type == BigInteger::class.java || type == BigDecimal::class.java

    @Suppress("UNCHECKED_CAST")
    fun <T> castTo(type: Class<T>): T {
        val value = toJavaValue()
        if (value == null || type.isInstance(value)) {
            return value as T
        }
        val text = value.toString()
        if (type == String::class.java) {
            return text as T
        }
        if (type == UUID::class.java) {
            return UUID.fromString(text) as T
        }
        if (type == Boolean::class.java || type == Boolean::class.javaObjectType) {
            return ("true".equals(text, ignoreCase = true) || "1" == text) as T
        }
        if (type == Char::class.java || type == Char::class.javaObjectType) {
            if (text.length != 1) {
                throw IllegalArgumentException("Expected a single character: $text")
            }
            return text[0] as T
        }
        val number = BigDecimal(text)
        if (type == BigDecimal::class.java) return number as T
        if (type == BigInteger::class.java) return number.toBigIntegerExact() as T
        if (type == Long::class.java || type == Long::class.javaObjectType) return number.longValueExact() as T
        if (type == Int::class.java || type == Int::class.javaObjectType) return number.intValueExact() as T
        if (type == Short::class.java || type == Short::class.javaObjectType) return number.shortValueExact() as T
        if (type == Byte::class.java || type == Byte::class.javaObjectType) return number.byteValueExact() as T
        if (type == Double::class.java || type == Double::class.javaObjectType) return number.toDouble() as T
        if (type == Float::class.java || type == Float::class.javaObjectType) return number.toFloat() as T
        throw IllegalArgumentException("Cannot cast JSON value to " + type.name)
    }

    fun contentEquals(other: Node?): Boolean {
        if (other == null || kind() != other.kind() || size() != other.size()) {
            return false
        }
        return when (kind()) {
            Kind.OBJECT -> {
                val fields = fieldsIterator()
                while (fields.hasNext()) {
                    val field = fields.next()
                    if (!field.value.contentEquals(other.get(field.key))) {
                        return false
                    }
                }
                true
            }
            Kind.ARRAY -> {
                for (i in 0 until size()) {
                    if (!get(i)!!.contentEquals(other.get(i))) {
                        return false
                    }
                }
                true
            }
            Kind.NUMBER -> castTo(BigDecimal::class.java).compareTo(other.castTo(BigDecimal::class.java)) == 0
            else -> Objects.equals(toJavaValue(), other.toJavaValue())
        }
    }

    fun contentHashCode(): Int =
        when (kind()) {
            Kind.OBJECT -> {
                var objectHash = 0
                val fields = fieldsIterator()
                while (fields.hasNext()) {
                    val field = fields.next()
                    objectHash += field.key.hashCode() xor field.value.contentHashCode()
                }
                objectHash
            }
            Kind.ARRAY -> {
                var arrayHash = 1
                for (i in 0 until size()) {
                    arrayHash = 31 * arrayHash + get(i)!!.contentHashCode()
                }
                arrayHash
            }
            Kind.NUMBER -> castTo(BigDecimal::class.java).stripTrailingZeros().hashCode()
            else -> Objects.hashCode(toJavaValue())
        }

    @Throws(Exception::class)
    fun <T> convertTo(targetType: Type, converter: JsonConverter): T =
        converter.convert<T>(toJavaValue(), targetType)

    @Throws(Exception::class)
    fun <T> convertTo(targetType: Class<T>, converter: JsonConverter): T =
        convertTo<T>(targetType as Type, converter)
}
