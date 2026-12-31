package org.babyfish.jimmer.error

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FIELD, AnnotationTarget.CLASS)
actual annotation class ErrorFields actual constructor(actual val value: Array<ErrorField>)
