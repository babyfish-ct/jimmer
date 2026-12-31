package org.babyfish.jimmer.json

import java.lang.reflect.Type

fun interface TypeCreator {

    fun createType(factory: JsonTypeFactory): Type
}
