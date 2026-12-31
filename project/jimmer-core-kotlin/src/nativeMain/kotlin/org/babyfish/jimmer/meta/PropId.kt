package org.babyfish.jimmer.meta

actual abstract class PropId internal actual constructor() {
    actual abstract fun asIndex(): Int
    actual abstract fun asName(): String

    private class Index(private val value: Int) : PropId() {
        override fun asIndex(): Int = value
        override fun asName(): String = unsafeNull()
        override fun hashCode(): Int = value
        override fun equals(other: Any?): Boolean = other is Index && other.value == value
        override fun toString(): String = value.toString()
    }

    private class Name(private val value: String) : PropId() {
        override fun asIndex(): Int = -1
        override fun asName(): String = value
        override fun hashCode(): Int = value.hashCode()
        override fun equals(other: Any?): Boolean = other is Name && other.value == value
        override fun toString(): String = value
    }

    actual companion object {
        @Suppress("UNCHECKED_CAST")
        private fun <T> unsafeNull(): T = null as T

        actual fun byIndex(index: Int): PropId {
            if (index < 0) throw IllegalArgumentException("value can not be less than 0")
            return Index(index)
        }

        actual fun byName(name: String?): PropId = Name(
            name?.takeIf { it.isNotEmpty() }
                ?: throw IllegalArgumentException("value can not be null or empty")
        )
    }
}
