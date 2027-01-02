package org.babyfish.jimmer.json

import java.lang.reflect.Type

interface JsonConverter {

    @Throws(Exception::class)
    fun <T> convert(value: Any?, targetType: Type): T

    @Throws(Exception::class)
    fun <T> convert(value: Any?, targetType: Class<T>): T =
        convert<T>(value, targetType as Type)

    @Throws(Exception::class)
    fun <T> convert(value: Any?, creator: TypeCreator): T =
        convert<T>(value, creator.createType(JsonTypeFactory))
}
