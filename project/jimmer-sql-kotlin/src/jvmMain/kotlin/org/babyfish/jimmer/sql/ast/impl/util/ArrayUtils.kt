package org.babyfish.jimmer.sql.ast.impl.util

import java.util.HashMap
import java.util.function.Function

class ArrayUtils private constructor() {

    companion object {

        private val EMPTY_BOOLEAN_ARR: Array<Boolean> = emptyArray()

        private val EMPTY_CHARACTER_ARR: Array<Char> = emptyArray()

        private val EMPTY_BYTE_ARR: Array<Byte> = emptyArray()

        private val EMPTY_SHORT_ARR: Array<Short> = emptyArray()

        private val EMPTY_INTEGER_ARR: Array<Int> = emptyArray()

        private val EMPTY_LONG_ARR: Array<Long> = emptyArray()

        private val EMPTY_FLOAT_ARR: Array<Float> = emptyArray()

        private val EMPTY_DOUBLE_ARR: Array<Double> = emptyArray()

        private val TO_OBJECT_MAP: Map<Class<*>, Function<Any, Array<Any?>>> = buildToObjectMap()

        @JvmStatic
        fun toObject(arr: Any?): Array<Any?> {
            if (arr == null || !arr.javaClass.isArray) {
                throw IllegalArgumentException("The argument `arr` is not array")
            }
            val func = TO_OBJECT_MAP[arr.javaClass.componentType]
            if (func != null) {
                return func.apply(arr)
            }
            return arr as Array<Any?>
        }

        @JvmStatic
        fun toObject(arr: BooleanArray?): Array<Boolean>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_BOOLEAN_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: CharArray?): Array<Char>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_CHARACTER_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: ByteArray?): Array<Byte>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_BYTE_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: ShortArray?): Array<Short>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_SHORT_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: IntArray?): Array<Int>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_INTEGER_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: LongArray?): Array<Long>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_LONG_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: FloatArray?): Array<Float>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_FLOAT_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @JvmStatic
        fun toObject(arr: DoubleArray?): Array<Double>? {
            if (arr == null) {
                return null
            }
            if (arr.isEmpty()) {
                return EMPTY_DOUBLE_ARR
            }
            return Array(arr.size) { arr[it] }
        }

        @Suppress("UNCHECKED_CAST")
        private fun buildToObjectMap(): MutableMap<Class<*>, Function<Any, Array<Any?>>> {
            val map = HashMap<Class<*>, Function<Any, Array<Any?>>>()
            map[Boolean::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as BooleanArray) as Array<Any?> }
            map[Char::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as CharArray) as Array<Any?> }
            map[Byte::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as ByteArray) as Array<Any?> }
            map[Short::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as ShortArray) as Array<Any?> }
            map[Int::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as IntArray) as Array<Any?> }
            map[Long::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as LongArray) as Array<Any?> }
            map[Float::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as FloatArray) as Array<Any?> }
            map[Double::class.javaPrimitiveType!!] =
                Function { arr -> toObject(arr as DoubleArray) as Array<Any?> }
            return map
        }

    }
}
