package org.babyfish.jimmer.sql

/**
 * Exposes the inheritance discriminator column as a readonly property.
 *
 * The decorated property is selectable by fetchers and table expressions, but
 * it is not a normal mutable column and is ignored by save/update paths.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class Discriminator
