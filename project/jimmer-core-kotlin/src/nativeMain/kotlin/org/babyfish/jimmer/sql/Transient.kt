package org.babyfish.jimmer.sql

import kotlin.reflect.KClass

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(
    AnnotationTarget.PROPERTY,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY_GETTER
)
annotation class Transient(
    val value: KClass<*> = Unit::class,
    val ref: String = ""
)
