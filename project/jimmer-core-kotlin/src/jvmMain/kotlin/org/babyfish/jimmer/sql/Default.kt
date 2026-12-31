package org.babyfish.jimmer.sql

/**
 * This annotation can be used to decorate scalar properties except `@Id`, `@Key` and `@Version`,
 * to specify default value for insert operation.
 *
 * - The default value only affects insert operation, update operation will never be affected
 *   (Unloaded properties still mean not updating)
 * - When inserting an object, if unloaded property is not filled by `DraftInterceptor`,
 *   this default value will be used
 *
 * @see DatabaseDefault
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class Default(val value: String)
