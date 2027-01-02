package org.babyfish.jimmer.sql

@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class OneToMany(
    /**
     * The property that owns the association.
     *
     * @return A property name of associated entity.
     */
    val mappedBy: String,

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
    val orderedProps: Array<OrderedProp> = [],

    val targetTransferMode: TargetTransferMode = TargetTransferMode.AUTO
)
