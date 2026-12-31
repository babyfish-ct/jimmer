package org.babyfish.jimmer.compat

import kotlin.reflect.KClass

actual typealias PlatformClass<T> = java.lang.Class<T>

actual fun platformClassOf(type: KClass<*>): PlatformClass<*> = type.java

actual fun platformClassSimpleName(type: PlatformClass<*>): String? = type.simpleName
