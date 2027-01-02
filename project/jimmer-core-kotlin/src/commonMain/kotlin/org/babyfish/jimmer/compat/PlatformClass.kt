package org.babyfish.jimmer.compat

import kotlin.reflect.KClass

/**
 * Platform-neutral class token. On the JVM this is an actual typealias for
 * `java.lang.Class`; native targets provide an opaque implementation.
 */
expect class PlatformClass<T> {
    fun getName(): String
    fun isAssignableFrom(other: PlatformClass<*>): Boolean
    fun isInstance(value: Any?): Boolean
    fun cast(value: Any?): T
}

expect fun platformClassOf(type: KClass<*>): PlatformClass<*>

expect fun platformClassSimpleName(type: PlatformClass<*>): String?
