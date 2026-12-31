package org.babyfish.jimmer.error

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FIELD, AnnotationTarget.CLASS)
expect annotation class ErrorFields(val value: Array<ErrorField> = [])
