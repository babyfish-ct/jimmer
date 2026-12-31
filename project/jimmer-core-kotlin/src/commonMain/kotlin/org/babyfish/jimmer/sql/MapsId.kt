package org.babyfish.jimmer.sql

/**
 * Marks an owning reference whose target id is mapped into the id of the declaring entity.
 *
 * If [value] is empty, the whole id of the declaring entity is mapped.
 * Otherwise, the value is a dot-separated path inside the declaring id.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class MapsId(val value: String = "")
