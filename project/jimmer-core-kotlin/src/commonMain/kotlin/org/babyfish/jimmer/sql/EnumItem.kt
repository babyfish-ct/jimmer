package org.babyfish.jimmer.sql

/**
 * @see EnumType
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FIELD)
annotation class EnumItem(
    val name: String = "",
    val ordinal: Int = -892374651
)
