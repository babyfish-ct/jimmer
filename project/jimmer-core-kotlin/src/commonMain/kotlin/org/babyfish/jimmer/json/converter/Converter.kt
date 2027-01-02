package org.babyfish.jimmer.json.converter

/**
 * @see LongToStringConverter
 * @see LongListToStringListConverter
 */
fun interface Converter<S, T> {

    fun output(value: S): T

    fun input(jsonValue: T): S {
        throw UnsupportedOperationException(
            "\"${this::class.qualifiedName}\" does not support the `input` method"
        )
    }
}
