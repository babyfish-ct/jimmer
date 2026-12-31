package org.babyfish.jimmer

/**
 * Generally speaking, this annotation does not need to be used,
 * and the scalar property does not need to be explicitly stated.
 *
 * If the property is of type `List<E>`, it will be treated as
 * special collection property whose element type must be Java class/interface.
 * For example, one-to-many and many-to-many associations, and their
 * `@org.babyfish.jimmer.sql.IdView` properties.
 *
 * However, sometimes `List<E>` may be just a JSON field, and even nested structures can appear
 * (for example: `List<List<E>>`), then this annotation or any other annotation decorated by
 * this annotation (e.g. `Serialized`) is needed to explicitly mark it.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(
    AnnotationTarget.PROPERTY,
    AnnotationTarget.CLASS,
    AnnotationTarget.ANNOTATION_CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY_GETTER
)
annotation class Scalar
