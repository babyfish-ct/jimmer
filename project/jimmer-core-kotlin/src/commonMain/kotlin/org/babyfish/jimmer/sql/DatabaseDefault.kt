package org.babyfish.jimmer.sql

/**
 * Marks a scalar column property whose insert-time default value is generated
 * by the database.
 *
 * When inserting an object, if this property is unloaded, Jimmer omits the
 * column from insert SQL so that the database default can take effect. The
 * optional [value] is treated as database schema metadata/documentation
 * only; Jimmer does not parse it and does not render it into insert SQL.
 *
 * @see Default
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class DatabaseDefault(val value: String = "")
