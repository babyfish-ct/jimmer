package org.babyfish.jimmer.client.meta

import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class DefaultFetcherOwner(val value: KClass<*>)
