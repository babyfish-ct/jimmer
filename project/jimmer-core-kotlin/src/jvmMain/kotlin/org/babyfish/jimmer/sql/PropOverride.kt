package org.babyfish.jimmer.sql

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
@JvmRepeatable(PropOverrides::class)
annotation class PropOverride(
    /**
     * @return Property name chain with the separator "."
     */
    val prop: String,
    val columnName: String
)
