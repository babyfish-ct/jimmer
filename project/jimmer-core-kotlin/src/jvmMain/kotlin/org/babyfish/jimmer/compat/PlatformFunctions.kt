package org.babyfish.jimmer.compat

actual typealias PlatformFunction<T, R> = java.util.function.Function<T, R>

actual typealias PlatformConsumer<T> = java.util.function.Consumer<T>

actual typealias PlatformSupplier<T> = java.util.function.Supplier<T>
