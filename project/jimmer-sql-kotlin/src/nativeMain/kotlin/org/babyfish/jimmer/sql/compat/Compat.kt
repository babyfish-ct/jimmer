package org.babyfish.jimmer.sql.compat

import kotlin.reflect.KClass

actual class PlatformClass<T> internal constructor(internal val kClass: KClass<*>?) {
    actual fun getName(): String =
        kClass?.qualifiedName ?: kClass?.simpleName ?: ""

    actual fun isAssignableFrom(other: PlatformClass<*>): Boolean =
        kClass != null && kClass == other.kClass

    actual fun isInstance(value: Any?): Boolean =
        kClass?.isInstance(value) ?: false

    @Suppress("UNCHECKED_CAST")
    actual fun cast(value: Any?): T {
        if (!isInstance(value)) {
            throw ClassCastException(
                "Cannot cast value \"$value\" to \"" + getName() + "\""
            )
        }
        return value as T
    }

    override fun equals(other: Any?): Boolean =
        other is PlatformClass<*> && kClass == other.kClass

    override fun hashCode(): Int = kClass?.hashCode() ?: 0
}

actual fun platformClassSimpleName(type: PlatformClass<*>): String? = type.kClass?.simpleName

actual fun platformClassComponentType(type: PlatformClass<*>): PlatformClass<*>? = null

actual fun platformClassIsArray(type: PlatformClass<*>): Boolean = false

actual class PlatformThreadLocal<T> actual constructor() {
    private var value: T? = null
    actual fun get(): T? = value
    actual fun set(value: T?) { this.value = value }
    actual fun remove() { value = null }
}

actual fun interface PlatformRunnable {
    actual fun run()
}

actual typealias PlatformFunction<T, R> = org.babyfish.jimmer.compat.PlatformFunction<T, R>

actual fun interface PlatformConsumer<T> {
    actual fun accept(t: T)
}

actual fun interface PlatformSupplier<T> {
    actual fun get(): T
}

actual fun interface PlatformBiFunction<T, U, R> {
    actual fun apply(t: T, u: U): R
}

actual fun interface PlatformBiPredicate<T, U> {
    actual fun test(t: T, u: U): Boolean
}

actual fun interface PlatformPredicate<T> {
    actual fun test(t: T): Boolean
}

actual fun interface PlatformBiConsumer<T, U> {
    actual fun accept(t: T, u: U)
}

actual fun interface PlatformIntSupplier {
    actual fun getAsInt(): Int
}

actual fun interface PlatformIntFunction<R> {
    actual fun apply(value: Int): R
}

actual interface PlatformStream<T>

actual interface PlatformSortedMap<K, V> : MutableMap<K, V>

private class EmptyJSortedMap<K, V> : PlatformSortedMap<K, V>, MutableMap<K, V> by mutableMapOf()

actual fun <K, V> emptyPlatformSortedMap(): PlatformSortedMap<K, V> = EmptyJSortedMap()

actual fun immutableTypeOf(type: PlatformClass<*>): org.babyfish.jimmer.meta.ImmutableType {
    val kClass = type.kClass
        ?: throw IllegalArgumentException("The class \"${type.getName()}\" is not a Kotlin class")
    return org.babyfish.jimmer.meta.ImmutableType.get(kClass)
}

actual fun platformClassOf(type: KClass<*>): PlatformClass<*> = PlatformClass<Any?>(type)

actual fun immutablePropOf(prop: kotlin.reflect.KProperty1<*, *>): org.babyfish.jimmer.meta.ImmutableProp =
    org.babyfish.jimmer.meta.immutablePropOfKProperty(prop)
