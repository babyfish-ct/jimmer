package org.babyfish.jimmer.sql

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class PropOverrides(val value: Array<PropOverride>)
