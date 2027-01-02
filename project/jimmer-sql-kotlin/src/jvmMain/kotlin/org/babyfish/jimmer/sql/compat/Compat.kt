package org.babyfish.jimmer.sql.compat

import org.babyfish.jimmer.kt.toImmutableProp

actual typealias PlatformClass<T> = java.lang.Class<T>

actual fun platformClassSimpleName(type: PlatformClass<*>): String? = type.simpleName

actual fun platformClassComponentType(type: PlatformClass<*>): PlatformClass<*>? = type.componentType

actual fun platformClassIsArray(type: PlatformClass<*>): Boolean = type.isArray

actual class PlatformThreadLocal<T> actual constructor() {
    private val delegate = java.lang.ThreadLocal<T>()
    actual fun get(): T? = delegate.get()
    actual fun set(value: T?) { delegate.set(value) }
    actual fun remove() = delegate.remove()
}

actual typealias PlatformRunnable = java.lang.Runnable

actual typealias PlatformFunction<T, R> = java.util.function.Function<T, R>

actual typealias PlatformConsumer<T> = java.util.function.Consumer<T>

actual typealias PlatformSupplier<T> = java.util.function.Supplier<T>

actual typealias PlatformBiFunction<T, U, R> = java.util.function.BiFunction<T, U, R>

actual typealias PlatformBiPredicate<T, U> = java.util.function.BiPredicate<T, U>

actual typealias PlatformPredicate<T> = java.util.function.Predicate<T>

actual typealias PlatformBiConsumer<T, U> = java.util.function.BiConsumer<T, U>

actual typealias PlatformIntSupplier = java.util.function.IntSupplier

actual typealias PlatformIntFunction<R> = java.util.function.IntFunction<R>

actual typealias PlatformStream<T> = java.util.stream.Stream<T>

actual typealias PlatformSortedMap<K, V> = java.util.SortedMap<K, V>

actual fun <K, V> emptyPlatformSortedMap(): PlatformSortedMap<K, V> = java.util.Collections.emptySortedMap()

actual fun immutableTypeOf(type: PlatformClass<*>): org.babyfish.jimmer.meta.ImmutableType =
    org.babyfish.jimmer.meta.ImmutableType.get(type)

actual fun platformClassOf(type: kotlin.reflect.KClass<*>): PlatformClass<*> = type.java

actual fun immutablePropOf(prop: kotlin.reflect.KProperty1<*, *>): org.babyfish.jimmer.meta.ImmutableProp =
    prop.toImmutableProp()
