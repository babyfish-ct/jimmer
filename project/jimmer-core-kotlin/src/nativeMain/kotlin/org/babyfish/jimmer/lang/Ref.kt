package org.babyfish.jimmer.lang

actual class Ref<T> private constructor(
    actual val value: T?
) {
    actual companion object {

        private val EMPTY = Ref<Any>(null)

        @Suppress("UNCHECKED_CAST")
        actual fun <T> of(value: T?): Ref<T> =
            if (value === null) {
                EMPTY as Ref<T>
            } else {
                Ref(value)
            }

        @Suppress("UNCHECKED_CAST")
        actual fun <T> empty(): Ref<T> =
            EMPTY as Ref<T>
    }
}
