package org.babyfish.jimmer.sql

/**
 * This annotation is only required by java, not kotlin.
 *
 * Since jimmer 0.9.87, this annotation is suggested
 * unconditionally for java project with DTO files, it
 * can make DTO error to be the first error of IDE,
 * not the last error of IDE, this is very helpful for
 * trouble resolving.
 *
 * The `jimmer-apt` handles these annotations:
 * - `org.babyfish.jimmer.Immutable`
 * - `org.babyfish.jimmer.sql.Entity`
 * - `org.babyfish.jimmer.sql.MappedSuperclass`
 * - `org.babyfish.jimmer.sql.Embeddable`
 * - `org.babyfish.jimmer.error.ErrorFamily`
 *
 * If the current project does not have any classes decorated by any one of above annotations,
 * the `jimmer-apt` will not be triggered, please write an unuseful empty class and use this
 * annotation to decorate it.
 */
@Retention(AnnotationRetention.SOURCE)
@Target(AnnotationTarget.CLASS)
annotation class EnableDtoGeneration
