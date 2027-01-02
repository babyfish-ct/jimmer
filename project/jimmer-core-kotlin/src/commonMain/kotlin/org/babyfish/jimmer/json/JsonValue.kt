package org.babyfish.jimmer.json

/**
 * Uses the result of a public, parameterless enum method as its JSON value.
 * Each constant must have a distinct, non-null value. Supported return types are
 * String, byte, short, int, long, and their boxed equivalents.
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class JsonValue
