package org.babyfish.jimmer

/**
 * Declares a formula property. For complex calculation, see
 * `org.babyfish.jimmer.sql.Transient`,
 * `org.babyfish.jimmer.sql.TransientResolver` of jimmer-sql and
 * `org.babyfish.jimmer.sql.kt.KTransientResolver` of jimmer-sql-kotlin.
 *
 * @see org.babyfish.jimmer.sql.Transient
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.FUNCTION)
annotation class Formula(
    /**
     * SQL expression of the formula property.
     */
    val sql: String = "",

    /**
     * Property names, not column names.
     *
     * Only needs to be specified when the decorated property is non-abstract.
     */
    val dependencies: Array<String> = []
)
