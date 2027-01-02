package org.babyfish.jimmer.compat

actual fun interface PlatformFunction<T, R> {
    actual fun apply(t: T): R
}

actual fun interface PlatformConsumer<T> {
    actual fun accept(t: T)
}

actual fun interface PlatformSupplier<T> {
    actual fun get(): T
}
