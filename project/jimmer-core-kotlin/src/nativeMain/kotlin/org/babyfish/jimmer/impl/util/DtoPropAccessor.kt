package org.babyfish.jimmer.impl.util

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.PlatformFunction
import org.babyfish.jimmer.json.converter.Converter
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import kotlin.reflect.KClass

/**
 * Native counterpart of the JVM [DtoPropAccessor].
 *
 * Hand-written DTO Kotlin code can use this helper without relying on JVM
 * reflection or `java.util.function.Function`.
 */
open class DtoPropAccessor private constructor(
    private val acceptNull: Boolean,
    private val propId: PropId?,
    private val propIds: Array<PropId>?,
    private val getterConverter: PlatformFunction<Any?, Any?>?,
    private val setterConverter: PlatformFunction<Any?, Any?>?
) {

    constructor(acceptNull: Boolean, propIds: IntArray) :
        this(acceptNull, propIds, null, null)

    constructor(
        acceptNull: Boolean,
        propIds: IntArray,
        getterConverter: PlatformFunction<Any?, Any?>?,
        setterConverter: PlatformFunction<Any?, Any?>?
    ) : this(
        acceptNull,
        toPropId(propIds),
        toPropIds(propIds),
        getterConverter,
        setterConverter
    )

    fun <T> get(immutable: Any, nullMessage: String): T {
        val value = get<T>(immutable)
        if (value == null) {
            throw IllegalArgumentException(nullMessage)
        }
        return value
    }

    fun isLoaded(immutable: Any): Boolean {
        var spi = immutable as ImmutableSpi
        val thePropId = propId
        if (thePropId != null) {
            return spi.__isLoaded(thePropId)
        }
        for (id in propIds!!) {
            if (!spi.__isLoaded(id)) {
                return false
            }
            val value = spi.__get(id)
            if (value !is ImmutableSpi) {
                return true
            }
            spi = value
        }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> get(immutable: Any): T {
        var spi = immutable as ImmutableSpi
        val mapper = getterConverter
        val thePropId = propId
        if (thePropId != null) {
            if (!spi.__isLoaded(thePropId)) {
                return null as T
            }
            val value = spi.__get(thePropId)
            return if (mapper != null && value != null) mapper.apply(value) as T else value as T
        }
        for (id in propIds!!) {
            if (!spi.__isLoaded(id)) {
                return null as T
            }
            val value = spi.__get(id)
            if (value !is ImmutableSpi) {
                return if (mapper != null && value != null) mapper.apply(value) as T else value as T
            }
            spi = value
        }
        return if (mapper != null) mapper.apply(spi) as T else spi as T
    }

    fun set(draft: Draft?, value: Any?) {
        if (draft == null) {
            throw IllegalArgumentException("draft cannot be null")
        }
        var theValue = value
        if (theValue != null && setterConverter != null) {
            theValue = setterConverter.apply(theValue)
        }
        if (theValue == null && !acceptNull) {
            return
        }

        var spi: DraftSpi? = draft as DraftSpi
        val thePropId = propId
        if (thePropId != null) {
            spi!!.__set(thePropId, theValue)
            return
        }

        val ids = propIds!!
        val depth = ids.size
        val sources = arrayOfNulls<DraftSpi>(depth)
        val props = arrayOfNulls<ImmutableProp>(depth)
        for (i in 0 until depth) {
            val id = ids[i]
            val currentSpi = spi
            if (currentSpi != null) {
                sources[i] = currentSpi
                props[i] = currentSpi.__type().getProp(id)
                val prop = props[i]!!
                spi = if (prop.targetType != null) {
                    if (currentSpi.__isLoaded(id)) currentSpi.__get(id) as DraftSpi? else null
                } else {
                    null
                }
            } else {
                props[i] = props[i - 1]!!.targetType!!.getProp(id)
            }
            if (props[i]!!.targetType == null && i + 1 < depth) {
                throw notAssociation(i)
            }
        }
        if (theValue == null && !props[depth - 1]!!.isNullable) {
            return
        }
        for (i in depth - 1 downTo 0) {
            val id = ids[i]
            val deeperValue = theValue
            val source = sources[i]
            if (source != null) {
                source.__set(id, theValue)
                break
            }
            val immutableType =
                if (i > 0) props[i - 1]!!.targetType!! else (draft as DraftSpi).__type()
            theValue = Internal.produce(
                immutableType,
                null,
                DraftConsumer<Any> { d ->
                    (d as DraftSpi).__set(id, deeperValue)
                }
            )
        }
    }

    companion object {

        private fun toPropId(propIds: IntArray): PropId? {
            if (propIds.isEmpty()) {
                throw IllegalArgumentException("`propIds` cannot be empty")
            }
            return if (propIds.size == 1) PropId.byIndex(propIds[0]) else null
        }

        private fun toPropIds(propIds: IntArray): Array<PropId>? {
            if (propIds.size <= 1) {
                return null
            }
            return Array(propIds.size) { i -> PropId.byIndex(propIds[i]) }
        }

        private fun notAssociation(index: Int): RuntimeException =
            IllegalArgumentException("props[$index] is not association")

        @Suppress("UNCHECKED_CAST")
        fun idListGetter(
            targetEntityType: KClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val targetType = ImmutableType.get(targetEntityType)
                val targetIdPropId = targetType.idProp!!.id
                val targets = arg as List<ImmutableSpi>
                val targetIds = ArrayList<Any?>(targets.size)
                if (targetIdConverter == null) {
                    for (target in targets) {
                        targetIds.add(target.__get(targetIdPropId))
                    }
                } else {
                    for (target in targets) {
                        targetIds.add(
                            (targetIdConverter as Converter<Any?, Any?>).output(
                                target.__get(targetIdPropId)
                            )
                        )
                    }
                }
                targetIds
            }

        @Suppress("UNCHECKED_CAST")
        fun idListSetter(
            targetEntityType: KClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val targetType = ImmutableType.get(targetEntityType)
                val targetIdPropId = targetType.idProp!!.id
                val targetIds = arg as List<Any?>
                val targets = ArrayList<Any?>(targetIds.size)
                if (targetIdConverter == null) {
                    for (targetId in targetIds) {
                        targets.add(
                            Internal.produce(targetType, null, DraftConsumer<Any> { draft ->
                                (draft as DraftSpi).__set(targetIdPropId, targetId)
                            })
                        )
                    }
                } else {
                    for (targetId in targetIds) {
                        targets.add(
                            Internal.produce(targetType, null, DraftConsumer<Any> { draft ->
                                (draft as DraftSpi).__set(
                                    targetIdPropId,
                                    (targetIdConverter as Converter<Any?, Any?>).input(targetId)
                                )
                            })
                        )
                    }
                }
                targets
            }

        @Suppress("UNCHECKED_CAST")
        fun idReferenceGetter(
            targetEntityType: KClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val targetType = ImmutableType.get(targetEntityType)
                val targetIdPropId = targetType.idProp!!.id
                if (targetIdConverter == null) {
                    (arg as ImmutableSpi).__get(targetIdPropId)
                } else {
                    (targetIdConverter as Converter<Any?, Any?>).output(
                        (arg as ImmutableSpi).__get(targetIdPropId)
                    )
                }
            }

        @Suppress("UNCHECKED_CAST")
        fun idReferenceSetter(
            targetEntityType: KClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val targetType = ImmutableType.get(targetEntityType)
                val targetIdPropId = targetType.idProp!!.id
                Internal.produce(targetType, null, DraftConsumer<Any> { draft ->
                    (draft as DraftSpi).__set(
                        targetIdPropId,
                        if (targetIdConverter == null) {
                            arg
                        } else {
                            (targetIdConverter as Converter<Any?, Any?>).input(arg)
                        }
                    )
                })
            }

        private fun requireKClass(type: PlatformClass<*>): KClass<*> =
            type.kClass ?: throw IllegalArgumentException("Unsupported platform class")

        fun idListGetter(
            targetEntityType: PlatformClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            idListGetter(requireKClass(targetEntityType), targetIdConverter)

        fun idListSetter(
            targetEntityType: PlatformClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            idListSetter(requireKClass(targetEntityType), targetIdConverter)

        fun idReferenceGetter(
            targetEntityType: PlatformClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            idReferenceGetter(requireKClass(targetEntityType), targetIdConverter)

        fun idReferenceSetter(
            targetEntityType: PlatformClass<*>,
            targetIdConverter: Converter<*, *>?
        ): PlatformFunction<Any?, Any?> =
            idReferenceSetter(requireKClass(targetEntityType), targetIdConverter)

        @Suppress("UNCHECKED_CAST")
        fun <E, D> objectListGetter(
            constructor: PlatformFunction<E, D>
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val entities = arg as List<E>
                val dtoList = ArrayList<D>(entities.size)
                for (entity in entities) {
                    dtoList.add(constructor.apply(entity))
                }
                dtoList
            }

        @Suppress("UNCHECKED_CAST")
        fun <E, D> objectListSetter(
            toEntity: PlatformFunction<D, E>
        ): PlatformFunction<Any?, Any?> =
            PlatformFunction { arg ->
                val dtoList = arg as List<D>
                val entities = ArrayList<E>(dtoList.size)
                for (dto in dtoList) {
                    entities.add(toEntity.apply(dto))
                }
                entities
            }

        @Suppress("UNCHECKED_CAST")
        fun <E, D> objectReferenceGetter(
            constructor: PlatformFunction<E, D>
        ): PlatformFunction<Any?, Any?> =
            constructor as PlatformFunction<Any?, Any?>

        @Suppress("UNCHECKED_CAST")
        fun <E, D> objectReferenceSetter(
            toImmutable: PlatformFunction<D, E>
        ): PlatformFunction<Any?, Any?> =
            toImmutable as PlatformFunction<Any?, Any?>
    }
}
