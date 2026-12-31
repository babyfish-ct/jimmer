package org.babyfish.jimmer.lang

import java.util.function.Supplier

open class Lazy<T : Any>(private val supplier: Supplier<T>) {

    private var value: T? = null

    private var initialized: Boolean = false

    @Suppress("UNCHECKED_CAST")
    open fun get(): T {
        if (initialized) {
            return value as T
        }
        val value = supplier.get()
        this.value = value
        initialized = true
        return value
    }
}
