package org.babyfish.jimmer.impl.util

import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ModelException
import java.lang.reflect.GenericArrayType
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.TypeVariable
import java.lang.reflect.WildcardType
import java.util.TreeMap

open class GenericValidator(
    private val prop: ImmutableProp,
    private val annotationType: Class<out Annotation>,
    private val configImplType: Class<*>,
    private val configItfType: Class<*>
) {

    private val parameters: Array<TypeVariable<*>>

    private val expectedMap = TreeMap<Int, Expected>()

    init {
        if (configImplType.isInterface || !configItfType.isAssignableFrom(configImplType)) {
            ex("it is not a class implements \"${configItfType.name}\"")
        }
        if (configImplType.typeParameters.isNotEmpty()) {
            ex("it has type parameters")
        }
        @Suppress("UNCHECKED_CAST")
        parameters = configItfType.typeParameters as Array<TypeVariable<*>>
    }

    fun expect(typeParameterIndex: Int, type: Type): GenericValidator =
        expect(typeParameterIndex, type, false)

    fun expect(typeParameterIndex: Int, type: Type, allowSubType: Boolean): GenericValidator {
        if (typeParameterIndex < 0 || typeParameterIndex >= parameters.size) {
            throw IllegalArgumentException(
                "The argument \"genericParameterIndex\" must between 0 and " +
                    (parameters.size - 1)
            )
        }
        val normalizedType = if (type is Class<*>) Classes.boxTypeOf(type) else type
        expectedMap[typeParameterIndex] =
            Expected(typeParameterIndex, normalizedType, allowSubType)
        return this
    }

    fun validate() {
        val arguments = Generics.getTypeArguments(configImplType, configItfType)
        for (expected in expectedMap.values) {
            val actualType = arguments[expected.typeParameterIndex]
            if (actualType == null) {
                ex(
                    "\"that type does not specify type arguments for \"" +
                        configItfType.name +
                        "\""
                )
            }
            if (expected.allowSubType) {
                if (!match(actualType, expected.type)) {
                    ex(
                        "that type specifies the type arguments[" +
                            expected.typeParameterIndex +
                            "] of \"" +
                            configItfType.name +
                            "\" as \"" +
                            actualType +
                            "\" which is cannot be assigned to the type \"" +
                            expected.type +
                            "\""
                    )
                }
            } else if (expected.type != actualType) {
                ex(
                    "that type specifies the type arguments[" +
                        expected.typeParameterIndex +
                        "] of \"" +
                        configItfType.name +
                        "\" as \"" +
                        actualType +
                        "\" which is not the expected type \"" +
                        expected.type +
                        "\""
                )
            }
        }
    }

    private fun ex(message: String) {
        throw ModelException(
            "Illegal property \"" +
                prop +
                "\", it does not accept the type \"" +
                configImplType.name +
                "\" configured by the annotation \"@" +
                annotationType.name +
                "\", " +
                message
        )
    }

    private class Expected(
        val typeParameterIndex: Int,
        val type: Type,
        val allowSubType: Boolean
    )

    companion object {

        private fun match(a: Type?, b: Type?): Boolean {
            if (a == null || b == null) {
                return a == b
            }
            val typeA = noWildcardType(a)
            val typeB = noWildcardType(b)
            if (typeA is ParameterizedType) {
                if (typeB !is ParameterizedType) {
                    return false
                }
                if (!match(typeA.ownerType, typeB.ownerType)) {
                    return false
                }
                if (!match(typeA.rawType, typeB.rawType)) {
                    return false
                }
                val arr1 = typeA.actualTypeArguments
                val arr2 = typeB.actualTypeArguments
                if (arr1.size != arr2.size) {
                    return false
                }
                for (i in arr1.size - 1 downTo 0) {
                    if (!match(arr1[i], arr2[i])) {
                        return false
                    }
                }
                return true
            }
            if (typeA is GenericArrayType) {
                if (typeB !is GenericArrayType) {
                    return false
                }
                return match(typeA.genericComponentType, typeB.genericComponentType)
            }
            return typeA == typeB
        }

        private fun noWildcardType(type: Type): Type =
            if (type is WildcardType) type.upperBounds[0] else type
    }
}
