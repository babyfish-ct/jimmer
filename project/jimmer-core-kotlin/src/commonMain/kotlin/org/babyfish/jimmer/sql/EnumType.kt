package org.babyfish.jimmer.sql

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class EnumType(
    val value: Strategy = Strategy.NAME
) {
    enum class Strategy {
        NAME,
        ORDINAL
    }
}
