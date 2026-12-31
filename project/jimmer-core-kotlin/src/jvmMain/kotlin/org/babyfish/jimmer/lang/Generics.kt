package org.babyfish.jimmer.lang

import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.GenericArrayType
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.TypeVariable
import java.lang.reflect.WildcardType
import java.util.Arrays
import java.util.Objects

/**
 * After upgrading to Java 25, the `TypeUtils` of `commons-lang3`
 * may cause errors; use this class to replace it.
 *
 * For example, there are some types:
 * ```
 * interface Data<T> { T get(); }
 * interface Matrix<T> : Data<T[][]> {}
 * interface DoubleMatrix : Matrix<Double>
 * ```
 * Then, execute:
 * ```
 * val type = Generics.getTypeArguments(DoubleMatrix::class.java, Data::class.java)
 * println(type.typeName)
 * ```
 * The result is `java.lang.Double[][]`.
 */
object Generics {

    private val EMPTY_TYPE_PARAMETERS = emptyArray<TypeVariable<*>>()

    private val EMPTY_TYPE_ARGUMENTS = emptyArray<Type>()

    @JvmStatic
    fun makeGenericArrayType(componentType: Type): GenericArrayType =
        GenericArrayTypeImpl(componentType)

    @JvmStatic
    fun makeWildcardType(upperBounds: Array<Type>?, lowerBounds: Array<Type>?): WildcardType =
        WildcardTypeImpl(upperBounds, lowerBounds)

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun makeParameterizedType(rawType: Class<*>, vararg arguments: Type): ParameterizedType =
        ParameterizedTypeImpl(rawType, rawType.enclosingClass, arguments as Array<Type>)

    @JvmStatic
    fun makeParameterizedType(
        rawType: Type,
        ownerType: Type?,
        arguments: Array<Type>
    ): ParameterizedType =
        ParameterizedTypeImpl(rawType, ownerType, arguments)

    @JvmStatic
    fun getTypeArguments(type: Type, toClass: Class<*>): Array<Type> {
        val typeParameters = toClass.typeParameters
        if (typeParameters.isEmpty()) {
            return emptyArray()
        }
        val ctx = findCtx(ResolveContext(type, toClass, null))
            ?: return Array(typeParameters.size) { typeParameters[it] }
        return Array(typeParameters.size) { ctx.resolve(typeParameters[it]) }
    }

    @JvmStatic
    fun resolve(type: Type, fromType: Type, declaringClass: Class<*>): Type {
        val ctx = findCtx(ResolveContext(fromType, declaringClass, null))
        return ctx?.resolve(type) ?: type
    }

    private fun findCtx(ctx: ResolveContext): ResolveContext? {
        val cls: Class<*> = if (ctx.type is Class<*>) {
            ctx.type as Class<*>
        } else {
            (ctx.type as ParameterizedType).rawType as Class<*>
        }
        if (cls == ctx.toClass) {
            return ctx
        }
        val superType = cls.genericSuperclass
        if (superType != null && superType != Any::class.java) {
            val baseCtx = findCtx(ctx.base(superType))
            if (baseCtx != null) {
                return baseCtx
            }
        }
        for (superItf in cls.genericInterfaces) {
            val baseCtx = findCtx(ctx.base(superItf))
            if (baseCtx != null) {
                return baseCtx
            }
        }
        return null
    }

    private class ResolveContext(
        val type: Type,
        val toClass: Class<*>,
        val parent: ResolveContext?
    ) {

        private var _typeParameters: Array<TypeVariable<*>>? = null

        private var _typeArguments: Array<Type>? = null

        fun base(type: Type): ResolveContext =
            ResolveContext(type, toClass, this)

        fun resolve(type: Type): Type {
            var current = type
            while (true) {
                val resolvedType = resolve0(current)
                if (resolvedType === current) {
                    return current
                }
                current = resolvedType
            }
        }

        private fun resolve0(type: Type): Type {
            if (type is GenericArrayType) {
                val componentType = type.genericComponentType
                val resolvedComponentType = resolve0(componentType)
                return if (componentType === resolvedComponentType) {
                    type
                } else if (resolvedComponentType is Class<*>) {
                    ReflectArray.newInstance(resolvedComponentType, 0).javaClass
                } else {
                    GenericArrayTypeImpl(resolvedComponentType)
                }
            }
            if (type is WildcardType) {
                var changed = false
                val upperBounds = type.upperBounds
                val resolvedUpperBounds = arrayOfNulls<Type>(upperBounds.size)
                for (i in upperBounds.size - 1 downTo 0) {
                    resolvedUpperBounds[i] = resolve0(upperBounds[i])
                    changed = changed || resolvedUpperBounds[i] !== upperBounds[i]
                }
                val lowerBounds = type.lowerBounds
                val resolvedLowerBounds = arrayOfNulls<Type>(lowerBounds.size)
                for (i in lowerBounds.size - 1 downTo 0) {
                    resolvedLowerBounds[i] = resolve0(lowerBounds[i])
                    changed = changed || resolvedLowerBounds[i] !== lowerBounds[i]
                }
                if (!changed) {
                    return type
                }
                return WildcardTypeImpl(upperBounds, lowerBounds)
            }
            if (type is ParameterizedType) {
                var changed = false
                val argumentTypes = type.actualTypeArguments
                val resolvedArgumentTypes = arrayOfNulls<Type>(argumentTypes.size)
                for (i in argumentTypes.size - 1 downTo 0) {
                    resolvedArgumentTypes[i] = resolve0(argumentTypes[i])
                    changed = changed || resolvedArgumentTypes[i] !== argumentTypes[i]
                }
                if (!changed) {
                    return type
                }
                return ParameterizedTypeImpl(
                    type.rawType,
                    type.ownerType,
                    resolvedArgumentTypes.requireNoNulls()
                )
            }
            return resolve1(type)
        }

        private fun resolve1(type: Type): Type {
            if (type is TypeVariable<*>) {
                var ctx: ResolveContext? = this
                while (ctx != null) {
                    val typeParameters = ctx.typeParameters()
                    val typeArguments = ctx.typeArguments()
                    for (i in typeParameters.size - 1 downTo 0) {
                        if (typeParameters[i] == type) {
                            return typeArguments[i]
                        }
                    }
                    ctx = ctx.parent
                }
            }
            return type
        }

        private fun typeParameters(): Array<TypeVariable<*>> {
            lazyInit()
            return _typeParameters!!
        }

        private fun typeArguments(): Array<Type> {
            lazyInit()
            return _typeArguments!!
        }

        private fun lazyInit() {
            if (_typeArguments != null) {
                return
            }
            if (type is ParameterizedType) {
                if (type.ownerType is ParameterizedType) {
                    throw UnsupportedOperationException(
                        "\"" +
                            Generics::class.java.name +
                            "\" does not support \"" +
                            type.typeName +
                            "\", which is parameterized type with owner type"
                    )
                }
                @Suppress("UNCHECKED_CAST")
                _typeParameters = (type.rawType as Class<*>).typeParameters as Array<TypeVariable<*>>
                _typeArguments = type.actualTypeArguments
            } else {
                _typeParameters = EMPTY_TYPE_PARAMETERS
                _typeArguments = EMPTY_TYPE_ARGUMENTS
            }
        }
    }

    private class GenericArrayTypeImpl(
        private val genericComponentType: Type
    ) : GenericArrayType {

        override fun getGenericComponentType(): Type = genericComponentType

        override fun getTypeName(): String = "${genericComponentType.typeName}[]"

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is GenericArrayType) {
                return false
            }
            return genericComponentType == other.genericComponentType
        }

        override fun hashCode(): Int = genericComponentType.hashCode()

        override fun toString(): String = typeName
    }

    private class WildcardTypeImpl(
        upperBounds: Array<Type>?,
        lowerBounds: Array<Type>?
    ) : WildcardType {

        private val upperBounds: Array<Type> = upperBounds ?: EMPTY_TYPE_ARGUMENTS

        private val lowerBounds: Array<Type> = lowerBounds ?: EMPTY_TYPE_ARGUMENTS

        override fun getUpperBounds(): Array<Type> = upperBounds.clone()

        override fun getLowerBounds(): Array<Type> = lowerBounds.clone()

        override fun getTypeName(): String {
            val builder = StringBuilder()
            builder.append('?')
            if (lowerBounds.isNotEmpty()) {
                builder.append(" super ")
                var addAnd = false
                for (lowerBound in lowerBounds) {
                    if (addAnd) {
                        builder.append(" & ")
                    } else {
                        addAnd = true
                    }
                    builder.append(lowerBound.typeName)
                }
            }
            if (upperBounds.isNotEmpty() &&
                (upperBounds.size != 1 || upperBounds[0] != Any::class.java)
            ) {
                builder.append(" extends ")
                var addAnd = false
                for (upperBound in upperBounds) {
                    if (addAnd) {
                        builder.append(" & ")
                    } else {
                        addAnd = true
                    }
                    builder.append(upperBound.typeName)
                }
            }
            return builder.toString()
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is WildcardType) {
                return false
            }
            return Objects.deepEquals(upperBounds, other.upperBounds) &&
                Objects.deepEquals(lowerBounds, other.lowerBounds)
        }

        override fun hashCode(): Int =
            Objects.hash(Arrays.hashCode(upperBounds), Arrays.hashCode(lowerBounds))

        override fun toString(): String = typeName
    }

    private class ParameterizedTypeImpl(
        private val rawType: Type,
        private val ownerType: Type?,
        actualTypeArguments: Array<Type>?
    ) : ParameterizedType {

        private val actualTypeArguments: Array<Type> =
            actualTypeArguments ?: EMPTY_TYPE_ARGUMENTS

        override fun getActualTypeArguments(): Array<Type> = actualTypeArguments.clone()

        override fun getRawType(): Type = rawType

        override fun getOwnerType(): Type? = ownerType

        override fun getTypeName(): String {
            val builder = StringBuilder()
            builder.append(rawType.typeName)
            builder.append("<")
            var addComma = false
            for (argument in actualTypeArguments) {
                if (addComma) {
                    builder.append(", ")
                } else {
                    addComma = true
                }
                builder.append(argument.typeName)
            }
            builder.append(">")
            return builder.toString()
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is ParameterizedType) {
                return false
            }
            return Objects.equals(rawType, other.rawType) &&
                Objects.equals(ownerType, other.ownerType) &&
                Objects.deepEquals(actualTypeArguments, other.actualTypeArguments)
        }

        override fun hashCode(): Int =
            Objects.hash(rawType, ownerType, Arrays.hashCode(actualTypeArguments))

        override fun toString(): String = typeName
    }
}
