package org.babyfish.jimmer.sql.compat

expect class PlatformClass<T> {
    fun getName(): String
    fun isAssignableFrom(other: PlatformClass<*>): Boolean
    fun isInstance(value: Any?): Boolean
    fun cast(value: Any?): T
}

expect fun platformClassSimpleName(type: PlatformClass<*>): String?

expect fun platformClassComponentType(type: PlatformClass<*>): PlatformClass<*>?

expect fun platformClassIsArray(type: PlatformClass<*>): Boolean

expect class PlatformThreadLocal<T> {
    constructor()
    fun get(): T?
    fun set(value: T?)
    fun remove()
}

expect fun interface PlatformRunnable {
    fun run()
}

expect fun interface PlatformFunction<T, R> {
    fun apply(t: T): R
}

expect fun interface PlatformConsumer<T> {
    fun accept(t: T)
}

expect fun interface PlatformSupplier<T> {
    fun get(): T
}

expect fun interface PlatformBiFunction<T, U, R> {
    fun apply(t: T, u: U): R
}

expect fun interface PlatformBiPredicate<T, U> {
    fun test(t: T, u: U): Boolean
}

expect fun interface PlatformPredicate<T> {
    fun test(t: T): Boolean
}

expect fun interface PlatformBiConsumer<T, U> {
    fun accept(t: T, u: U)
}

expect fun interface PlatformIntSupplier {
    fun getAsInt(): Int
}

expect fun interface PlatformIntFunction<R> {
    fun apply(value: Int): R
}

expect interface PlatformStream<T>

expect interface PlatformSortedMap<K, V> : MutableMap<K, V>

expect fun <K, V> emptyPlatformSortedMap(): PlatformSortedMap<K, V>

expect fun immutableTypeOf(type: PlatformClass<*>): org.babyfish.jimmer.meta.ImmutableType

expect fun platformClassOf(type: kotlin.reflect.KClass<*>): PlatformClass<*>

expect fun immutablePropOf(prop: kotlin.reflect.KProperty1<*, *>): org.babyfish.jimmer.meta.ImmutableProp
