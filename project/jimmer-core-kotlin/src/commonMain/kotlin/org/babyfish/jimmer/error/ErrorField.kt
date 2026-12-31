package org.babyfish.jimmer.error

import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FIELD, AnnotationTarget.CLASS)
@Repeatable
expect annotation class ErrorField(
    val name: String,
    val type: KClass<*>,
    val list: Boolean = false,
    val nullable: Boolean = false,
    val doc: String = ""
)
