package org.babyfish.jimmer.json.converter

import kotlin.reflect.KClass

/** Converts an immutable model property between its Java and JSON representations. */
@Retention(AnnotationRetention.RUNTIME)
@Target(
    AnnotationTarget.PROPERTY,
    AnnotationTarget.ANNOTATION_CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY_GETTER
)
annotation class JsonConverter(
    val value: KClass<out Converter<*, *>>
)
