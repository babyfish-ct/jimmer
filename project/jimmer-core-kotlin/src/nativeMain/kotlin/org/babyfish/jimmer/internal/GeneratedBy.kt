package org.babyfish.jimmer.internal

import kotlin.reflect.KClass

@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE, AnnotationTarget.PROPERTY, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.FUNCTION)
annotation class GeneratedBy(
    val type: KClass<*> = Any::class,
    val file: String = "",
    val prompt: String = ""
)
