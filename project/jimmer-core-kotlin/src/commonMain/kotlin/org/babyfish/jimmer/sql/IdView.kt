package org.babyfish.jimmer.sql

/**
 * For example,
 * ```java
 * public interface Book {
 *
 *     @ManyToOne
 *     BookStore store();
 *
 *     @OneToMany
 *     List<Author> authors();
 *
 *     @IdView
 *     Long storeId();
 *
 *     @IdView("authors")
 *     List<Long> authorIds();
 * }
 * ```
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class IdView(val value: String = "")
