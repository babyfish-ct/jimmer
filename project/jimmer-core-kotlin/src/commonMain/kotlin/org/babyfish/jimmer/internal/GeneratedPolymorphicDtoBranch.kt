package org.babyfish.jimmer.internal

import kotlin.reflect.KClass

@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS)
annotation class GeneratedPolymorphicDtoBranch(val value: KClass<*>)
