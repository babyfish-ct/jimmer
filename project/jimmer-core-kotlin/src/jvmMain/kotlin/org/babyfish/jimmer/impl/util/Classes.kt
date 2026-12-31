package org.babyfish.jimmer.impl.util

import java.util.Collections
import java.util.LinkedHashSet

object Classes {

    @JvmField
    var INT_TYPES: Set<@JvmSuppressWildcards Class<*>> = Collections.unmodifiableSet(
        LinkedHashSet(
            listOf(
                Byte::class.javaPrimitiveType!!,
                Short::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Long::class.javaPrimitiveType!!,
                Byte::class.java,
                Short::class.java,
                Int::class.java,
                Long::class.java
            )
        )
    )

    @JvmStatic
    fun boxTypeOf(type: Class<*>): Class<*> {
        if (type.isPrimitive) {
            if (type == Boolean::class.javaPrimitiveType) return Boolean::class.javaObjectType
            if (type == Char::class.javaPrimitiveType) return Char::class.javaObjectType
            if (type == Byte::class.javaPrimitiveType) return Byte::class.javaObjectType
            if (type == Short::class.javaPrimitiveType) return Short::class.javaObjectType
            if (type == Int::class.javaPrimitiveType) return Int::class.javaObjectType
            if (type == Long::class.javaPrimitiveType) return Long::class.javaObjectType
            if (type == Float::class.javaPrimitiveType) return Float::class.javaObjectType
            if (type == Double::class.javaPrimitiveType) return Double::class.javaObjectType
        }
        return type
    }

    @JvmStatic
    fun primitiveTypeOf(type: Class<*>): Class<*> {
        if (type == Boolean::class.javaObjectType) return Boolean::class.javaPrimitiveType!!
        if (type == Char::class.javaObjectType) return Char::class.javaPrimitiveType!!
        if (type == Byte::class.javaObjectType) return Byte::class.javaPrimitiveType!!
        if (type == Short::class.javaObjectType) return Short::class.javaPrimitiveType!!
        if (type == Int::class.javaObjectType) return Int::class.javaPrimitiveType!!
        if (type == Long::class.javaObjectType) return Long::class.javaPrimitiveType!!
        if (type == Float::class.javaObjectType) return Float::class.javaPrimitiveType!!
        if (type == Double::class.javaObjectType) return Double::class.javaPrimitiveType!!
        return type
    }

    @JvmStatic
    fun matches(a: Class<*>, b: Class<*>): Boolean {
        if (a == b) return true
        return boxTypeOf(a) == boxTypeOf(b)
    }

    @JvmStatic
    fun classExists(className: String): Boolean =
        try {
            Class.forName(className)
            true
        } catch (ex: Throwable) {
            false
        }
}
