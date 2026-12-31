package org.babyfish.jimmer.error

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class ErrorFamily(val value: String = "")
