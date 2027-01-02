package org.babyfish.jimmer

import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class ClientException(
    val family: String = "",
    val code: String = "",
    val subTypes: Array<KClass<*>> = []
)
