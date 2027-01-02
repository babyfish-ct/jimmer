package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.Dto
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformFunction
import kotlin.reflect.KClass

/**
 * Native metadata descriptor for a hand-written (or otherwise Kotlin-defined)
 * [Dto] type.
 *
 * Kotlin/Native has no JVM-style static field reflection, so [of] resolves
 * metadata from the metadata registered by [DtoMetadata] construction or by
 * [register]. Hand-written DTO companions can therefore expose:
 *
 * ```
 * companion object {
 *     val METADATA: DtoMetadata<Entity, MyView> =
 *         DtoMetadata(MyView::class, fetcher, ::MyView)
 * }
 * ```
 */
class DtoMetadata<E, V : Any>(
    private val dtoTypeField: KClass<V>?,
    private val fetcherField: Fetcher<E>,
    private val converterField: PlatformFunction<E, V>
) {

    constructor(
        dtoTypeField: PlatformClass<V>?,
        fetcherField: Fetcher<E>,
        converterField: PlatformFunction<E, V>
    ) : this(dtoTypeField?.kClass as KClass<V>?, fetcherField, converterField)

    /**
     * Constructor compatible with JVM `DtoMetadata(fetcher, converter)`.
     */
    constructor(
        fetcher: Fetcher<E>,
        converter: PlatformFunction<E, V>
    ) : this(null as KClass<V>?, fetcher, converter)

    init {
        if (dtoTypeField != null) {
            registerUnchecked(dtoTypeField, this)
        }
    }

    val dtoType: KClass<V>?
        get() = dtoTypeField

    val fetcher: Fetcher<E>
        get() = fetcherField

    val converter: PlatformFunction<E, V>
        get() = converterField

    fun getDtoType(): KClass<V>? = dtoTypeField

    fun getFetcher(): Fetcher<E> = fetcherField

    fun getConverter(): PlatformFunction<E, V> = converterField

    override fun hashCode(): Int =
        31 * fetcherField.hashCode() + converterField.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        other as DtoMetadata<*, *>
        return fetcherField == other.fetcherField && converterField == other.converterField
    }

    override fun toString(): String =
        "ViewMetadata{fetcher=$fetcherField, converter=$converterField}"

    private fun withDtoType(dtoType: KClass<*>): DtoMetadata<E, V> {
        @Suppress("UNCHECKED_CAST")
        return DtoMetadata(dtoType as KClass<V>, fetcherField, converterField)
    }

    companion object {

        private val REGISTRY = mutableMapOf<KClass<*>, DtoMetadata<*, *>>()

        private fun registerUnchecked(
            dtoType: KClass<*>,
            metadata: DtoMetadata<*, *>
        ) {
            REGISTRY[dtoType] = metadata
        }

        /**
         * Explicit registration point for Kotlin/Native DTO metadata.
         */
        @Suppress("UNCHECKED_CAST")
        fun <E, V : Any> register(
            dtoType: KClass<V>,
            metadata: DtoMetadata<E, V>
        ): DtoMetadata<E, V> {
            REGISTRY[dtoType] = metadata
            return metadata
        }

        fun <E, V : Any> of(dtoType: PlatformClass<V>): DtoMetadata<E, V> =
            of<E, V>(dtoType.kClass as KClass<V>? ?: throw IllegalArgumentException("Unsupported platform class"))

        @Suppress("UNCHECKED_CAST")
        fun <E, V : Any> of(dtoType: KClass<V>): DtoMetadata<E, V> {
            val metadata = REGISTRY[dtoType]
                ?: throw IllegalArgumentException(
                    "The type \"${dtoType.qualifiedName ?: dtoType}\" has no registered DTO metadata. " +
                        "On Kotlin/Native, hand-written DTOs must construct or register " +
                        "DtoMetadata(dtoType, fetcher, converter) before calling DtoMetadata.of."
                )
            return (if (metadata.dtoType != null) metadata else metadata.withDtoType(dtoType))
                as DtoMetadata<E, V>
        }

        @Suppress("UNCHECKED_CAST")
        fun <E, V : Any> of(
            dtoType: KClass<V>,
            fetcher: Fetcher<E>,
            converter: PlatformFunction<E, V>
        ): DtoMetadata<E, V> {
            val existing = REGISTRY[dtoType] as? DtoMetadata<E, V>
            if (existing != null) {
                return existing
            }
            return DtoMetadata(dtoType, fetcher, converter)
        }
    }
}
