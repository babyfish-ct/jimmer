package org.babyfish.jimmer.sql

/**
 * In general, developers should use [ManyToMany] to map many-to-many associations,
 * and the corresponding middle table should only have two foreign key fields.
 *
 * However, if developer want to add more business fields to the middle table,
 * [ManyToMany] is no longer applicable and this annotation is the unique choice.
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class ManyToManyView(
    /**
     * The name of a one-to-many association property
     * pointing from the current entity to the middle entity
     */
    val prop: String,

    /**
     * The name of a many-to-one association property
     * pointing from the middle entity to target entity
     */
    val deeperProp: String = ""
)
