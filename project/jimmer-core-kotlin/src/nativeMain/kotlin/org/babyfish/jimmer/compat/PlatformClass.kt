package org.babyfish.jimmer.compat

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

actual fun platformClassOf(type: KClass<*>): PlatformClass<*> = PlatformClass<Any?>(type)

actual fun platformClassSimpleName(type: PlatformClass<*>): String? = type.kClass?.simpleName
