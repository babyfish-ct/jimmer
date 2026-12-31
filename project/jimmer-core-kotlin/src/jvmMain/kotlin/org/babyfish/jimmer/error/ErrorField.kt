package org.babyfish.jimmer.error

import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FIELD, AnnotationTarget.CLASS)
@JvmRepeatable(ErrorFields::class)
actual annotation class ErrorField actual constructor(
    actual val name: String,
    actual val type: KClass<*>,
    actual val list: Boolean,
    actual val nullable: Boolean,
    actual val doc: String
)
