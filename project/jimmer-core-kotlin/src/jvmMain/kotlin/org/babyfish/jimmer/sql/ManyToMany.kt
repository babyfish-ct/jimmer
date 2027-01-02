package org.babyfish.jimmer.sql

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class ManyToMany(
    /**
     * The property that owns the association. Required unless the relationship is unidirectional.
     *
     * Once `mappedBy` is specified, the current property is just a mirror of the property in
     * the opposite entity that truly owns this association. Do not use `@JoinColumn` or `@JoinTable`
     * for association mapping.
     *
     * Unlike JPA, for bidirectional associations, Jimmer allows developers to arbitrarily decide
     * which side to be `mappedBy` side, which does not affect save behaviors.
     *
     * @return A property name of associated entity.
     */
    val mappedBy: String = "",

    /**
     * This configuration is used by object fetcher.
     *
     * Object fetcher supports property-level filter so that the order by associated objects can be dynamically
     * controlled. However, fetching association property with property-level filter ignores the association cache.
     *
     * In order to resolve this problem, you can specify the default order for associated objects.
     *
     * @return The ordered properties of associated objects
     */
    val orderedProps: Array<OrderedProp> = []
)
