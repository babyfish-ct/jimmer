package org.babyfish.jimmer.sql.ast.impl.util


import kotlin.jvm.JvmStatic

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

        @JvmStatic
        fun toObject(arr: Any?): Array<Any?> {
            @Suppress("UNCHECKED_CAST")
            return when (arr) {
                null -> throw IllegalArgumentException("The argument `arr` is not array")
                is Array<*> -> arr as Array<Any?>
                is BooleanArray -> toObject(arr) as Array<Any?>
                is CharArray -> toObject(arr) as Array<Any?>
                is ByteArray -> toObject(arr) as Array<Any?>
                is ShortArray -> toObject(arr) as Array<Any?>
                is IntArray -> toObject(arr) as Array<Any?>
                is LongArray -> toObject(arr) as Array<Any?>
                is FloatArray -> toObject(arr) as Array<Any?>
                is DoubleArray -> toObject(arr) as Array<Any?>
                else -> throw IllegalArgumentException("The argument `arr` is not array")
            }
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


    }
}
