package org.babyfish.jimmer.sql

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class Entity(
    val microServiceName: String = "",
    val instantiability: EntityInstantiability = EntityInstantiability.AUTO
)
