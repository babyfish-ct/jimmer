package org.babyfish.jimmer

/**
 * Specifies that an interface is an immutable interface.
 *
 * Don't use it on ORM entity type!
 *
 * If a top-level user interface is decorated with
 * this annotation or [org.babyfish.jimmer.sql.Entity],
 * the Annotation Processor will generate more source code for it.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class Immutable
