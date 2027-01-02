package org.babyfish.jimmer.json

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.lang.Generics
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Type

object JsonTypeFactory {

    fun constructType(type: Type?): Type? = type

    fun constructParametricType(rawType: Class<*>, vararg arguments: Type): Type {
        val types: Array<Type> = Array(arguments.size) { index ->
            val argument = arguments[index]
            if (argument is Class<*>) Classes.boxTypeOf(argument) else argument
        }
        return Generics.makeParameterizedType(rawType, *types)
    }

    fun constructArrayType(elementType: Type): Type =
        if (elementType is Class<*>) ReflectArray.newInstance(elementType, 0).javaClass
        else Generics.makeGenericArrayType(elementType)

    fun constructCollectionType(collectionType: Class<*>, elementType: Type): Type =
        constructParametricType(collectionType, elementType)

    fun constructListType(elementType: Type): Type =
        constructCollectionType(List::class.java, elementType)

    fun constructMapType(mapType: Class<*>, keyType: Type, valueType: Type): Type =
        constructParametricType(mapType, keyType, valueType)

    fun constructMapType(keyType: Type, valueType: Type): Type =
        constructMapType(Map::class.java, keyType, valueType)
}
