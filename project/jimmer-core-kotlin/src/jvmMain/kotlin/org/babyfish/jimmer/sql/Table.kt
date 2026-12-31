package org.babyfish.jimmer.sql

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class Table(
    val name: String,
    val schema: String = ""
)
