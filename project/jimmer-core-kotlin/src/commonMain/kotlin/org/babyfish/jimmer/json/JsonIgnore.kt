package org.babyfish.jimmer.json

/** Excludes a logical model property from JSON input and output. */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.FIELD)
annotation class JsonIgnore(
    /** Set to false to include a property ignored by its model declaration. */
    val value: Boolean = true
)
