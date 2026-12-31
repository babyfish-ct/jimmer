package org.babyfish.jimmer.sql

import org.babyfish.jimmer.Scalar

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(
    AnnotationTarget.PROPERTY,
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY_GETTER
)
@Scalar
annotation class Serialized
