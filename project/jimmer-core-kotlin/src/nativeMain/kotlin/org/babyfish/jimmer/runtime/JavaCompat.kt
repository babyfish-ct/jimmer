package org.babyfish.jimmer.runtime

import kotlin.reflect.KClass

/** On Kotlin/Native the JVM class token is represented by KClass. */
val <T : Any> KClass<T>.java: KClass<T>
    get() = this
