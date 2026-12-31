package org.babyfish.jimmer.meta

actual abstract class PropId internal actual constructor() {

    actual abstract fun asIndex(): Int

    actual abstract fun asName(): String

    private class Index(value: Int) : PropId() {

        private val value: Int

        init {
            if (value < 0) {
                throw IllegalArgumentException("value can not be less than 0")
            }
            this.value = value
        }

        override fun asIndex(): Int = value

        override fun asName(): String = unsafeNull()

        override fun hashCode(): Int = value

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Index
            return value == other.value
        }

        override fun toString(): String = value.toString()

        companion object {
            @JvmField
            val CACHED_INDICES: Array<Index> = Array(512) { Index(it) }
        }
    }

    private class Name(value: String?) : PropId() {

        private val value: String

        init {
            if (value == null || value.isEmpty()) {
                throw IllegalArgumentException("value can not be null or empty")
            }
            this.value = value
        }

        override fun asIndex(): Int = -1

        override fun asName(): String = value

        override fun hashCode(): Int = value.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Name
            return value == other.value
        }

        override fun toString(): String = value
    }

    actual companion object {

        @Suppress("UNCHECKED_CAST")
        private fun <T> unsafeNull(): T = null as T

        @JvmStatic
        actual fun byIndex(index: Int): PropId {
            if (index < Index.CACHED_INDICES.size) {
                return Index.CACHED_INDICES[index]
            }
            return Index(index)
        }

        @JvmStatic
        actual fun byName(name: String?): PropId = Name(name)
    }
}
