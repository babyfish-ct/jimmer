package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.Dto
import org.babyfish.jimmer.lang.Generics
import java.lang.reflect.Modifier
import java.lang.reflect.Type
import java.util.Objects
import java.util.function.Function

class DtoMetadata<E, V>(
    private val dtoTypeField: Class<V>?,
    private val fetcherField: Fetcher<E>,
    private val converterField: Function<E, V>
) {

    /**
     * This constructor should not be invoked by developer,
     * it is designed for code generator.
     */
    constructor(
        fetcher: Fetcher<E>,
        converter: Function<E, V>
    ) : this(null, fetcher, converter)

    @get:JvmName("__dtoType")
    val dtoType: Class<V>?
        get() = dtoTypeField

    @get:JvmName("__fetcher")
    val fetcher: Fetcher<E>
        get() = fetcherField

    @get:JvmName("__converter")
    val converter: Function<E, V>
        get() = converterField

    fun getDtoType(): Class<V>? = dtoTypeField

    fun getFetcher(): Fetcher<E> = fetcherField

    fun getConverter(): Function<E, V> = converterField

    override fun hashCode(): Int = Objects.hash(fetcherField, converterField)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as DtoMetadata<*, *>
        return fetcherField == other.fetcherField && converterField == other.converterField
    }

    override fun toString(): String =
        "ViewMetadata{fetcher=$fetcherField, converter=$converterField}"

    private fun withDtoType(dtoType: Class<*>): DtoMetadata<E, V> =
        DtoMetadata(dtoType as Class<V>, fetcherField, converterField)

    companion object {

        private val CACHE: ClassValue<DtoMetadata<*, *>> = object : ClassValue<DtoMetadata<*, *>>() {
            override fun computeValue(type: Class<*>): DtoMetadata<*, *> = create(type)
        }

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E, V : Dto<E>> of(dtoType: Class<V>): DtoMetadata<E, V> =
            CACHE.get(dtoType) as DtoMetadata<E, V>

        private fun create(dtoType: Class<*>): DtoMetadata<*, *> {
            if (!Dto::class.java.isAssignableFrom(dtoType)) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" does not inherit \"" +
                        Dto::class.java.name +
                        "\""
                )
            }
            val types: Array<Type> = Generics.getTypeArguments(dtoType, Dto::class.java)
            if (types.isEmpty()) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" does not specify the generic parameter of \"" +
                        Dto::class.java.name +
                        "\""
                )
            }
            val type = types[0]
            if (type !is Class<*> || !type.isInterface) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" is illegal, the generic parameter of \"" +
                        Dto::class.java.name +
                        "\" must be specified"
                )
            }
            val entityType = type
            val metadataField = try {
                dtoType.getDeclaredField("METADATA").takeIf {
                    Modifier.isStatic(it.modifiers) && Modifier.isFinal(it.modifiers)
                }
            } catch (ex: NoSuchFieldException) {
                null
            }
            if (metadataField == null) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" is illegal, there is not static final field \"METADATA\""
                )
            }
            if (metadataField.type != DtoMetadata::class.java) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" is illegal, the type of \"" +
                        metadataField +
                        "\" must be \"" +
                        DtoMetadata::class.java.name +
                        "\""
                )
            }
            val typeArguments = Generics.getTypeArguments(
                metadataField.genericType,
                DtoMetadata::class.java
            )
            if (typeArguments[0] != entityType) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" is illegal, the first generic argument of the return type of \"" +
                        metadataField +
                        "\" must be \"" +
                        entityType.name +
                        "\""
                )
            }
            if (typeArguments[1] != dtoType) {
                throw IllegalArgumentException(
                    "The type \"" +
                        dtoType.name +
                        "\" is illegal, the first generic argument of the return type of \"" +
                        metadataField +
                        "\" must be \"" +
                        dtoType.name +
                        "\""
                )
            }
            metadataField.isAccessible = true
            try {
                val metadata = metadataField.get(null) as DtoMetadata<*, *>
                return if (metadata.dtoType != null) metadata else metadata.withDtoType(dtoType)
            } catch (ex: IllegalAccessException) {
                throw AssertionError("Internal bug", ex)
            }
        }
    }
}
