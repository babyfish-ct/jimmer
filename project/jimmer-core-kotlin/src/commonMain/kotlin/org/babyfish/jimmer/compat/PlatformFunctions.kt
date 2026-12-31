package org.babyfish.jimmer.compat

expect fun interface PlatformFunction<T, R> {
    fun apply(t: T): R
}

expect fun interface PlatformConsumer<T> {
    fun accept(t: T)
}

expect fun interface PlatformSupplier<T> {
    fun get(): T
}
