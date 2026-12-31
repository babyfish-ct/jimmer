package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.Embeddable
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.MappedSuperclass
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import java.lang.reflect.Type
import java.util.UUID
import java.util.function.Consumer
import java.util.function.Function

interface ScalarProvider<T, S> {

    val scalarType: Type
        get() = Meta.of(javaClass).scalarType

    @Suppress("UNCHECKED_CAST")
    val sqlType: Class<S>
        get() = Meta.of(javaClass).sqlType as Class<S>

    @Throws(Exception::class)
    fun toScalar(sqlValue: S): T

    @Throws(Exception::class)
    fun toSql(scalarValue: T): S

    /**
     * User can override this property, it can return null, empty or handled property.
     *
     * - Null or empty: Global scalar provider, can be applied to any properties
     * - Otherwise: Property-specific scalar provider
     */
    fun getHandledProps(): Collection<ImmutableProp>? = null

    fun isJsonScalar(): Boolean = false

    fun reader(): Reader<S>? = null

    class Meta private constructor(
        val scalarType: Type,
        val sqlType: Class<*>,
    ) {

        companion object {

            private val META_CACHE: ClassCache<Meta> = ClassCache<Meta> { create(it) }

            @JvmStatic
            fun of(scalarProviderType: Class<*>): Meta = META_CACHE.get(scalarProviderType)

            @JvmStatic
            fun create(scalarProviderType: Class<*>): Meta {
                if (!ScalarProvider::class.java.isAssignableFrom(scalarProviderType)) {
                    throw IllegalArgumentException(
                        "The `scalarProviderType` \"" +
                            scalarProviderType.name +
                            "\" + does not implement \"" +
                            ScalarProvider::class.java.name +
                            "\""
                    )
                }
                val argTypes = Generics.getTypeArguments(scalarProviderType, ScalarProvider::class.java)
                if (argTypes.isEmpty()) {
                    throw IllegalStateException(
                        "Illegal type \"" +
                            scalarProviderType.name +
                            "\", it does not specify generic arguments for \"" +
                            ScalarProvider::class.java.name +
                            "\""
                    )
                }
                val scalarType = argTypes[0]
                val sqlType = argTypes[1] as Class<*>
                validateScalarType(scalarType)
                return Meta(scalarType, sqlType)
            }

            @JvmStatic
            fun validateScalarType(scalarType: Type) {

                if (scalarType == UUID::class.java) {
                    return // UUID is standard type, but it can be overridden by ScalarProvider
                }

                if (scalarType !is Class<*>) {
                    return
                }
                val scalarClass = scalarType

                if (scalarType == java.lang.Void.TYPE) {
                    throw IllegalArgumentException(
                        "Illegal scalar type \"" +
                            scalarClass.name +
                            "\", it cannot be void"
                    )
                }
                if (scalarType == Any::class.java) {
                    throw IllegalArgumentException(
                        "Illegal scalar type \"" +
                            scalarClass.name +
                            "\", scalar provider does not support object type which means any"
                    )
                }
                if (TupleImplementor::class.java.isAssignableFrom(scalarClass)) {
                    throw IllegalArgumentException(
                        "Illegal scalar type \"" +
                            scalarClass.name +
                            "\", scalar provider does not support tuple type"
                    )
                }
                val annotationType = getOrmAnnotationType(scalarClass)
                if (annotationType != null) {
                    throw IllegalArgumentException(
                        "Illegal scalar type \"" +
                            scalarClass.name +
                            "\", scalar provider does not support scalar type which is decorated by \"@" +
                            annotationType.name +
                            "\""
                    )
                }
            }

            private fun getOrmAnnotationType(type: Class<*>?): Class<*>? {
                if (type == null) {
                    return null
                }
                if (type != Any::class.java) {
                    if (type.isAnnotationPresent(Entity::class.java)) {
                        return Entity::class.java
                    }
                    if (type.isAssignableFrom(MappedSuperclass::class.java)) {
                        return MappedSuperclass::class.java
                    }
                    if (type.isAssignableFrom(Embeddable::class.java)) {
                        return Embeddable::class.java
                    }
                }
                var annoType = getOrmAnnotationType(type.superclass)
                if (annoType != null) {
                    return annoType
                }
                for (interfaceType in type.interfaces) {
                    annoType = getOrmAnnotationType(interfaceType)
                    if (annoType != null) {
                        return annoType
                    }
                }
                return null
            }
        }
    }

    companion object {

        @JvmStatic
        fun <E : Enum<E>> enumProviderByString(
            enumType: Class<E>,
        ): ScalarProvider<E, String> = enumProviderByString(enumType, null)

        @JvmStatic
        fun <E : Enum<E>> enumProviderByString(
            enumType: Class<E>,
            block: Consumer<EnumProviderBuilder<E, String>>?,
        ): ScalarProvider<E, String> {
            val builder = EnumProviderBuilder.of(
                enumType,
                String::class.java,
                Function<E, String> { it.name }
            )
            if (block != null) {
                block.accept(builder)
            }
            return builder.build()
        }

        @JvmStatic
        fun <E : Enum<E>> enumProviderByInt(
            enumType: Class<E>,
        ): ScalarProvider<E, Int> = enumProviderByInt(enumType, null)

        @JvmStatic
        fun <E : Enum<E>> enumProviderByInt(
            enumType: Class<E>,
            block: Consumer<EnumProviderBuilder<E, Int>>?,
        ): ScalarProvider<E, Int> {
            val builder = EnumProviderBuilder.of(
                enumType,
                Int::class.javaObjectType,
                Function<E, Int> { it.ordinal }
            )
            if (block != null) {
                block.accept(builder)
            }
            return builder.build()
        }

        @JvmStatic
        fun uuidByByteArray(): ScalarProvider<UUID, ByteArray> =
            AbstractScalarProvider.UUID_BY_BYTE_ARRAY

        @JvmStatic
        fun uuidByString(): ScalarProvider<UUID, String> =
            AbstractScalarProvider.UUID_BY_STRING
    }
}
