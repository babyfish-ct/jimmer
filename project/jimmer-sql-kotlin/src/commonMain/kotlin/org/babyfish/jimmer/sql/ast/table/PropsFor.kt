package org.babyfish.jimmer.sql.ast.table

import kotlin.reflect.KClass

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class PropsFor(
    val value: KClass<*>
)
