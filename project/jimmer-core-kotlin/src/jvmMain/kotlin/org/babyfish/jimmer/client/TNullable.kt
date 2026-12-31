package org.babyfish.jimmer.client

/**
 * **Java-only** annotation
 *
 * Kotlin uses `?` to describe the nullity metadata,
 * so it is unnecessary to use some annotations such as
 * [org.jetbrains.annotations.Nullable].
 *
 * For java, [org.jetbrains.annotations.Nullable]
 * can be used to describe nullity metadata, and intellij
 * can support it well, like this
 * ```java
 * @Nullable
 * Type value;
 * ```
 *
 * Unfortunately, this annotation can only be used to
 * decorate field, parameter or return type. it cannot
 * be used decorated generic type arguments like this
 * ```java
 * List<@Nullable ElementType> values; //Compilation error
 * ```
 *
 * Be different with that annotation, this [TNullable]
 * can be used decorated generic type arguments
 * ```java
 * List<@TNullable ElementType> values;
 * ```
 */
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.TYPE, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class TNullable
