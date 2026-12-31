package org.babyfish.jimmer

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal

object ImmutableObjects {

    @Suppress("UNCHECKED_CAST")
    private fun <T> unsafeCast(value: Any?): T = value as T

    /**
     * Jimmer object is dynamic, none properties are mandatory.
     *
     * This method can ask whether a property of the object is specified.
     *
     * @param immutable Object instance
     * @param prop      Property id
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException The first argument is immutable object created by jimmer
     */
    @JvmStatic
    fun isLoaded(immutable: Any?, prop: PropId): Boolean {
        if (immutable is ImmutableSpi) {
            return immutable.__isLoaded(prop)
        }
        throw IllegalArgumentException("The first argument is immutable object created by jimmer")
    }

    /**
     * Jimmer object is dynamic, none properties are mandatory.
     *
     * This method can ask whether a property of the object is specified.
     *
     * @param immutable Object instance
     * @param prop      Property name
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException The first argument is immutable object created by jimmer
     */
    @JvmStatic
    fun isLoaded(immutable: Any?, prop: String): Boolean {
        if (immutable is ImmutableSpi) {
            return immutable.__isLoaded(prop)
        }
        throw IllegalArgumentException("The first argument is immutable object created by jimmer")
    }

    /**
     * Jimmer object is dynamic, none properties are mandatory.
     *
     * This method can ask whether a property of the object is specified.
     *
     * @param immutable Object instance
     * @param prop      Property
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException The first argument is immutable object created by jimmer
     */
    @JvmStatic
    fun isLoaded(immutable: Any?, prop: ImmutableProp): Boolean =
        isLoaded(immutable, prop.id)

    /**
     * Jimmer object is dynamic, none properties are mandatory.
     *
     * This method can ask whether a property of the object is specified.
     *
     * @param immutable Object instance
     * @param prop      Property
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException The first argument is immutable object created by jimmer
     */
    @JvmStatic
    fun isLoaded(immutable: Any?, prop: TypedProp<*, *>): Boolean =
        isLoaded(immutable, prop.unwrap().id)

    @JvmStatic
    fun isLoadedChain(immutable: Any?, vararg propIds: PropId): Boolean {
        var spi: ImmutableSpi? = immutable as ImmutableSpi?
        val parentCount = propIds.size - 1
        if (parentCount == -1) {
            return true
        }
        for (i in 0 until parentCount) {
            val current = spi ?: return true
            val propId = propIds[i]
            if (!current.__isLoaded(propId)) {
                return false
            }
            val value = current.__get(propId)
            if (value is ImmutableSpi) {
                spi = value
            } else if (current.__type().getProp(propId).isReferenceList(TargetLevel.ENTITY)) {
                val list = value as List<Any?>
                val itemPropIds = propIds.copyOfRange(i + 1, propIds.size)
                for (item in list) {
                    if (!isLoadedChain(item, *itemPropIds)) {
                        return false
                    }
                }
                return true
            } else if (value != null) {
                throw IllegalArgumentException(
                    "The properties[" +
                        i +
                        "] \"" +
                        current.__type().getProp(propId) +
                        "\" is neither association nor embedded property"
                )
            }
        }
        return spi == null || spi.__isLoaded(propIds[parentCount])
    }

    /**
     * Get the property value of immutable object,
     * if the property is not loaded, exception will be thrown.
     *
     * @param immutable Object instance
     * @param prop      Property id
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException There are two possibilities
     *                                  - The first argument is immutable object created by jimmer
     *                                  - The second argument is not a valid property name of immutable object
     * @throws UnloadedException        The property is not loaded
     */
    @JvmStatic
    fun get(immutable: Any?, prop: PropId): Any =
        unsafeCast(get0(immutable, prop))

    private fun get0(immutable: Any?, prop: PropId): Any? {
        if (immutable is ImmutableSpi) {
            return immutable.__get(prop)
        }
        throw IllegalArgumentException("The first argument is immutable object created by jimmer")
    }

    /**
     * Get the property value of immutable object,
     * if the property is not loaded, exception will be thrown.
     *
     * @param immutable Object instance
     * @param prop      Property name
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException There are two possibilities
     *                                  - The first argument is immutable object created by jimmer
     *                                  - The second argument is not a valid property name of immutable object
     * @throws UnloadedException        The property is not loaded
     */
    @JvmStatic
    fun get(immutable: Any?, prop: String): Any =
        unsafeCast(get0(immutable, prop))

    private fun get0(immutable: Any?, prop: String): Any? {
        if (immutable is ImmutableSpi) {
            return immutable.__get(prop)
        }
        throw IllegalArgumentException("The first argument is immutable object created by jimmer")
    }

    /**
     * Get the property value of immutable object,
     * if the property is not loaded, exception will be thrown.
     *
     * @param immutable Object instance
     * @param prop      Property
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException There are two possibilities
     *                                  - The first argument is immutable object created by jimmer
     *                                  - The second argument is not a valid property name of immutable object
     * @throws UnloadedException        The property is not loaded
     */
    @JvmStatic
    fun get(immutable: Any?, prop: ImmutableProp): Any =
        get(immutable, prop.id)

    /**
     * Get the property value of immutable object,
     * if the property is not loaded, exception will be thrown.
     *
     * @param T       The entity type
     * @param X       The property type
     * @param immutable Object instance
     * @param prop      Property
     * @return Whether the property of the object is specified.
     * @throws IllegalArgumentException There are two possibilities
     *                                  - The first argument is immutable object created by jimmer
     *                                  - The second argument is not a valid property name of immutable object
     * @throws UnloadedException        The property is not loaded
     */
    @JvmStatic
    fun <T, X> get(immutable: T, prop: TypedProp<T, X>): X =
        unsafeCast(get(immutable, prop.unwrap().id))

    /**
     * Get the discriminator represented by the actual immutable type.
     * Unlike reading the discriminator property, this does not require that
     * property to be loaded.
     *
     * @param immutable Object instance
     * @return The discriminator, or `null` if the object does not belong
     * to an inheritance hierarchy or its actual type is not instantiable
     * @throws IllegalArgumentException The argument is not an immutable object
     *                                  created by jimmer
     */
    @JvmStatic
    fun getDiscriminator(immutable: Any): Any? {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The argument is not immutable object created by jimmer")
        }
        val type = immutable.__type()
        val inheritanceInfo = type.inheritanceInfo
        return inheritanceInfo?.getDiscriminatorValue(type)
    }

    @JvmStatic
    fun isIdOnly(immutable: Any?): Boolean {
        if (immutable == null) {
            return false
        }
        if (immutable is ImmutableSpi) {
            val spi = immutable
            val type = spi.__type()
            val idProp: ImmutableProp? = type.idProp
            if (idProp == null) {
                throw IllegalArgumentException("The object type \"$type\" does not have id property")
            }
            for (prop in type.props.values) {
                if (prop.isId) {
                    if (!spi.__isLoaded(prop.id)) {
                        return false
                    }
                } else if (spi.__isLoaded(prop.id)) {
                    return false
                }
            }
            return true
        }
        throw IllegalArgumentException("The first argument is immutable object created by jimmer")
    }

    @JvmStatic
    fun <T> makeIdOnly(type: Class<T>, id: Any?): T? =
        makeIdOnly<T>(ImmutableType.get(type), id)

    @JvmStatic
    fun <T> makeIdOnly(type: ImmutableType, id: Any?): T? {
        val idProp: ImmutableProp? = type.idProp
        if (idProp == null) {
            throw IllegalArgumentException("No id property in \"$type\"")
        }
        if (id == null) {
            return null
        }
        // Context-free builders also use this method for id views, including during cache deserialization.
        // Do not let their immutable results retain a draft from the caller's active context.
        return unsafeCast(
            Internal.produce(type, null, true) { draft ->
                val targetDraft = draft as DraftSpi
                targetDraft.__set(idProp.id, id)
            }
        )
    }

    @JvmStatic
    fun isLonely(immutable: Any?): Boolean {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The first argument is immutable object created by jimmer")
        }

        val spi = immutable
        val type = spi.__type()
        for (prop in type.props.values) {
            if (!(prop.isAssociation(TargetLevel.ENTITY) && spi.__isLoaded(prop.id))) {
                continue
            }
            if (!prop.isColumnDefinition) {
                return false
            }
            val target = spi.__get(prop.id) as ImmutableSpi?
            if (target != null && !isIdOnly(target)) {
                return false
            }
        }
        return true
    }

    @JvmStatic
    fun <T> toLonely(immutable: T): T {
        if (immutable == null) {
            return immutable
        }
        val spi = immutable as ImmutableSpi
        val type = spi.__type()
        return unsafeCast(
            Internal.produce(type, immutable) { draft ->
                for (prop in type.props.values) {
                    val propId = prop.id
                    if (prop.isAssociation(TargetLevel.ENTITY) && spi.__isLoaded(propId)) {
                        if (prop.isColumnDefinition) {
                            val target = spi.__get(propId) as ImmutableSpi?
                            if (target != null) {
                                val targetType = prop.targetType!!
                                val targetIdPropId = targetType.idProp!!.id
                                if (!target.__isLoaded(targetIdPropId)) {
                                    (draft as DraftSpi).__unload(propId)
                                } else if (!isIdOnly(target)) {
                                    val targetId = target.__get(targetIdPropId)
                                    (draft as DraftSpi).__set(
                                        propId,
                                        makeIdOnly<Any?>(targetType, targetId)
                                    )
                                }
                            }
                        } else {
                            (draft as DraftSpi).__unload(propId)
                        }
                    }
                }
            }
        )
    }

    @JvmStatic
    fun <T> toIdOnly(immutables: Iterable<@JvmSuppressWildcards T>): Collection<T> {
        if (immutables is Set<*>) {
            return toIdOnly(immutables as Set<T>)
        }
        val idOnlyList: MutableList<T> =
            if (immutables is Collection<*>) {
                ArrayList(immutables.size)
            } else {
                ArrayList()
            }
        for (immutable in immutables) {
            idOnlyList.add(unsafeCast(toIdOnlySingle(immutable)))
        }
        return idOnlyList
    }

    @JvmStatic
    fun <T> toIdOnly(immutables: Set<@JvmSuppressWildcards T>): Set<T> {
        val idOnlySet: MutableSet<T> = LinkedHashSet((immutables.size * 4 + 2) / 3)
        for (immutable in immutables) {
            idOnlySet.add(unsafeCast(toIdOnlySingle(immutable)))
        }
        return idOnlySet
    }

    @JvmStatic
    fun <T> toIdOnly(immutables: List<@JvmSuppressWildcards T>): List<T> {
        val idOnlyList: MutableList<T> = ArrayList(immutables.size)
        for (immutable in immutables) {
            idOnlyList.add(unsafeCast(toIdOnlySingle(immutable)))
        }
        return idOnlyList
    }

    @JvmStatic
    fun <T> toIdOnly(immutable: T): T =
        unsafeCast(toIdOnlySingle(immutable))

    private fun toIdOnlySingle(immutable: Any?): Any? {
        if (immutable == null) {
            return null
        }
        val spi = immutable as ImmutableSpi
        val type = spi.__type()
        val idProp: ImmutableProp? = type.idProp
        if (idProp == null) {
            throw IllegalArgumentException(
                "Cannot convert \"$type\" to id only object because it is not entity"
            )
        }
        if (!spi.__isLoaded(idProp.id)) {
            throw IllegalArgumentException(
                "Cannot convert \"$type\" to id only object because its id property \"" +
                    idProp +
                    "\""
            )
        }
        return makeIdOnly<Any?>(type, spi.__get(idProp.id))
    }

    /**
     * Convert an object to a JSON string with the default Jackson codec.
     * If the object is jimmer immutable object, unspecified properties can be automatically ignored.
     *
     * @param immutable Any object
     * @return JSON string
     * @see toString
     */
    @JvmStatic
    fun toString(immutable: Any?): String =
        toString(immutable, JsonCodec.jsonCodec())

    /**
     * Convert an object to a JSON string with an explicit JSON codec.
     * If the object is jimmer immutable object, unspecified properties can be automatically ignored.
     *
     * @param immutable Any object
     * @param jsonCodec JSON codec
     * @return JSON string
     */
    @JvmStatic
    fun toString(immutable: Any?, jsonCodec: JsonCodec): String {
        try {
            return jsonCodec.writer().writeAsString(immutable)
        } catch (e: Exception) {
            throw IllegalArgumentException("Can't serialize object", e)
        }
    }

    /**
     * Convert a JSON string to an object with the default Jackson codec.
     *
     * @param type Object type, can be interface type.
     * @return Deserialized object
     * @see fromString
     */
    @JvmStatic
    fun <I> fromString(type: Class<I>, json: String): I =
        fromString(type, json, JsonCodec.jsonCodec())

    @JvmStatic
    fun <I> fromString(type: Class<I>, json: String, jsonCodec: JsonCodec): I {
        try {
            return jsonCodec.readerFor(type).read(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("Can't deserialize object ", e)
        }
    }

    @JvmStatic
    @SafeVarargs
    fun <I> merge(vararg parts: I): I {
        val spis = ArrayList<ImmutableSpi>(parts.size)
        for (part in parts) {
            if (part == null) {
                continue
            }
            if (part !is ImmutableSpi) {
                throw IllegalArgumentException("Each element of `parts` must be immutable object")
            }
            if (spis.isNotEmpty()) {
                if (spis[0].__type() != part.__type()) {
                    throw IllegalArgumentException(
                        "All element of `parts` must belong to same type, but both \"" +
                            spis[0].__type() +
                            "\" and \"" +
                            part.__type() +
                            "\" are found"
                    )
                }
            }
            spis.add(part)
        }
        if (spis.size == 1) {
            return unsafeCast(spis[0])
        }
        return unsafeCast(
            Internal.produce(spis[0].__type(), null) { draft ->
                for (spi in spis) {
                    mergeDraft(draft as DraftSpi, spi)
                }
            }
        )
    }

    private fun mergeDraft(target: DraftSpi, source: ImmutableSpi) {
        for (prop in source.__type().props.values) {
            val propId = prop.id
            if (source.__isLoaded(propId)) {
                target.__set(propId, source.__get(propId))
            }
        }
    }

    @JvmStatic
    fun <I> deepClone(immutable: I): I {
        if (immutable == null) {
            return immutable
        }
        val immutableType = ImmutableType.get(immutable!!.javaClass)
        return unsafeCast(deepClone(immutableType, immutable))
    }

    private fun deepClone(type: ImmutableType, immutable: Any?): Any? {
        val from = immutable as ImmutableSpi
        return Internal.produce(type, null) { draft ->
            val to = draft as DraftSpi
            for (prop in type.props.values) {
                val propId = prop.id
                if (prop.isView || !prop.isMutable || !from.__isLoaded(propId)) {
                    continue
                }
                if (prop.isReferenceList(TargetLevel.OBJECT)) {
                    val targetType = prop.targetType
                    val targets = from.__get(propId) as List<Any?>
                    val clonedTargets: MutableList<Any?> = ArrayList(targets.size)
                    for (target in targets) {
                        clonedTargets.add(deepClone(targetType, target))
                    }
                    to.__set(propId, clonedTargets)
                } else if (prop.isReference(TargetLevel.OBJECT)) {
                    val target = from.__get(propId)
                    if (target != null) {
                        to.__set(propId, deepClone(prop.targetType, target))
                    }
                } else {
                    to.__set(propId, from.__get(propId))
                }
            }
        }
    }

    @JvmStatic
    fun isLogicalDeleted(o: Any?): Boolean {
        if (o !is ImmutableSpi) {
            return false
        }
        val spi = o
        val info = spi.__type().logicalDeletedInfo ?: return false
        val propId = info.prop.id
        if (!spi.__isLoaded(propId)) {
            return false
        }
        return info.isDeleted(spi.__get(propId))
    }

    @JvmStatic
    fun <T> emptyStringToNull(s: Set<@JvmSuppressWildcards T>): Set<T> {
        val newSet: MutableSet<T> = LinkedHashSet((s.size * 4 + 2) / 3)
        for (e in s) {
            newSet.add(emptyStringToNullImpl(e))
        }
        return newSet
    }

    @JvmStatic
    fun <T> emptyStringToNull(c: Collection<@JvmSuppressWildcards T>): List<T> {
        val newList: MutableList<T> = ArrayList(c.size)
        for (e in c) {
            newList.add(emptyStringToNullImpl(e))
        }
        return newList
    }

    @JvmStatic
    fun <T> emptyStringToNull(o: T): T {
        if (o is Set<*>) {
            return unsafeCast(emptyStringToNull(unsafeCast<Set<T>>(o)))
        }
        if (o is Collection<*>) {
            return unsafeCast(emptyStringToNull(unsafeCast<List<T>>(o)))
        }
        return emptyStringToNullImpl(o)
    }

    private fun <T> emptyStringToNullImpl(o: T): T {
        if (o !is ImmutableSpi) {
            return o
        }
        val spi = o
        return unsafeCast(
            Internal.produce(spi.__type(), o) { draft ->
                val draftSpi = draft as DraftSpi
                for (prop in spi.__type().props.values) {
                    if (!prop.isNullable) {
                        continue
                    }
                    val propId = prop.id
                    if (!spi.__isLoaded(propId)) {
                        continue
                    }
                    if (prop.returnClass == String::class.java) {
                        val value = spi.__get(propId)
                        if ("" == value) {
                            draftSpi.__set(propId, null)
                        }
                    } else if (prop.isAssociation(TargetLevel.OBJECT)) {
                        val value = spi.__get(propId)
                        if (value == null) {
                            continue
                        }
                        if (value is Collection<*>) {
                            draftSpi.__set(propId, emptyStringToNull(unsafeCast<Collection<Any?>>(value)))
                        } else {
                            draftSpi.__set(propId, emptyStringToNullImpl(value))
                        }
                    }
                }
            }
        )
    }
}
