package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.meta.immutableObjectGetDiscriminator
import org.babyfish.jimmer.meta.immutablePropIsDiscriminator
import org.babyfish.jimmer.meta.immutableTypeDiscriminatorValue
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.runtime.ImmutableSpi

class KeyMatcherImpl(
    private val type: ImmutableType,
    map: Map<String, Set<ImmutableProp>>
) : KeyMatcher {

    private val groupMap: Map<String, Set<ImmutableProp>>

    private val items: Array<Item>

    override val allProps: List<ImmutableProp>

    init {
        if (map.isEmpty()) {
            throw IllegalArgumentException("The argument `map` cannot be empty")
        }
        val reverseMap = HashMap<Set<String>, String>()
        val itemList = ArrayList<Item>()
        val groupMap0 = LinkedHashMap<String, Set<ImmutableProp>>()
        val allProps0 = LinkedHashSet<ImmutableProp>()
        for ((group, props) in map) {
            val propNames = LinkedHashSet<String>((props.size * 4 + 2) / 3)
            for (prop in props) {
                if (!propNames.add(prop.name)) {
                    throw IllegalArgumentException(
                        "Conflict key group \"" +
                            group +
                            "\", duplicated key property name \"" +
                            prop.name +
                            "\""
                    )
                }
            }
            val conflictGroup = reverseMap.put(propNames, group)
            if (conflictGroup != null) {
                throw IllegalArgumentException(
                    "Conflict key group \"" +
                        conflictGroup +
                        "\" and \"" +
                        group +
                        "\", both of them are bound by property names: " +
                        propNames
                )
            }
            val standardProps = LinkedHashSet<ImmutableProp>((props.size * 4 + 2) / 3)
            for (prop in props) {
                if (prop.declaringType === type) {
                    standardProps.add(prop)
                } else if (prop.declaringType.isAssignableFrom(type)) {
                    standardProps.add(type.getProp(prop.name))
                } else {
                    throw IllegalArgumentException(
                        "The property \"" +
                            prop +
                            "\" does not belong to \"" +
                            type +
                            "\""
                    )
                }
            }
            groupMap0[group] = standardProps.toSet()
            allProps0.addAll(standardProps)
            val propIds = standardProps.map { it.id }.toTypedArray()
            itemList.add(Item(propIds, group))
        }
        itemList.sortWith { a, b -> b.propIds.size - a.propIds.size }
        this.groupMap = groupMap0.toMap()
        this.items = itemList.toTypedArray()
        this.allProps = allProps0.toList()
    }

    override fun toMap(): Map<String, Set<ImmutableProp>> = groupMap

    override fun match(entity: Any?): KeyMatcher.Group? {
        if (entity == null) {
            return null
        }
        val spi = entity as? ImmutableSpi
        if (spi == null || !type.isAssignableFrom(spi.__type())) {
            throw IllegalArgumentException(
                "The expected type is \"" +
                    type +
                    "\", but the actual type is \"" +
                    (entity::class.qualifiedName ?: entity::class.simpleName ?: "unknown") +
                    "\""
            )
        }
        for (item in items) {
            if (item.isLoaded(spi)) {
                return KeyMatcher.Group(item.group, groupMap.getValue(item.group))
            }
        }
        return null
    }

    override fun match(props: Iterable<ImmutableProp>): KeyMatcher.Group? {
        val propIds = HashSet<PropId>()
        for (prop in props) {
            if (!prop.declaringType.isAssignableFrom(type)) {
                return null
            }
            propIds.add(prop.id)
        }
        for (item in items) {
            var unmatched = false
            for (propId in item.propIds) {
                if (!propIds.contains(propId) && !isImplicitDiscriminatorProp(propId)) {
                    unmatched = true
                    break
                }
            }
            if (!unmatched) {
                return KeyMatcher.Group(item.group, groupMap.getValue(item.group))
            }
        }
        return null
    }

    override fun missedProps(props: Iterable<ImmutableProp>): List<ImmutableProp> {
        val missedProps = ArrayList<ImmutableProp>()
        val propIds = HashSet<PropId>()
        for (prop in props) {
            if (!prop.declaringType.isAssignableFrom(type)) {
                return unsafeCast(null)
            }
            propIds.add(prop.id)
        }
        for (item in items) {
            var mached = false
            var unmatched = false
            for (propId in item.propIds) {
                if (propIds.contains(propId) || isImplicitDiscriminatorProp(propId)) {
                    mached = true
                } else {
                    unmatched = true
                }
                if (mached && unmatched) {
                    break
                }
            }
            if (mached && unmatched) {
                for (itemPropId in item.propIds) {
                    if (!propIds.contains(itemPropId) && !isImplicitDiscriminatorProp(itemPropId)) {
                        missedProps.add(type.getProp(itemPropId))
                    }
                }
            }
        }
        return missedProps
    }

    override fun hashCode(): Int = groupMap.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false
        val that = other as KeyMatcherImpl
        return groupMap == that.groupMap
    }

    override fun toString(): String = "KeyGroup$groupMap"

    private fun isImplicitDiscriminatorProp(propId: PropId): Boolean {
        val prop = type.getProp(propId)
        return immutablePropIsDiscriminator(prop) && immutableTypeDiscriminatorValue(type) != null
    }

    private inner class Item(
        val propIds: Array<PropId>,
        val group: String
    ) {

        private var targetIdPropIds: Array<PropId?>? = null

        fun isLoaded(spi: ImmutableSpi): Boolean {
            for (propId in propIds) {
                val prop = type.getProp(propId)
                if (immutablePropIsDiscriminator(prop) && immutableObjectGetDiscriminator(spi) != null) {
                    continue
                }
                if (!spi.__isLoaded(prop.id)) {
                    return false
                }
            }
            val targetIdPropIds = resolveTargetIdPropIds()
            if (targetIdPropIds.isNotEmpty()) {
                for (i in propIds.indices.reversed()) {
                    val targetIdPropId = targetIdPropIds[i]
                    if (targetIdPropId != null) {
                        val target = spi.__get(propIds[i]) as ImmutableSpi?
                        if (target != null && !target.__isLoaded(targetIdPropId)) {
                            throw IllegalArgumentException(
                                "Illegal entity \"" +
                                    spi +
                                    "\", its key property \"" +
                                    spi.__type().getProp(targetIdPropId) +
                                    "\" is loaded but the \"" +
                                    target.__type().idProp +
                                    "\" of that associated object is not loaded"
                            )
                        }
                    }
                }
            }
            return true
        }

        private fun resolveTargetIdPropIds(): Array<PropId?> {
            var arr = targetIdPropIds
            if (arr == null) {
                val type = this@KeyMatcherImpl.type
                if (propIds.isEmpty()) {
                    arr = EMPTY_PROP_IDS
                } else {
                    val newArr = arrayOfNulls<PropId>(propIds.size)
                    for (i in propIds.indices.reversed()) {
                        val prop = type.getProp(propIds[i])
                        if (prop.isReference(TargetLevel.PERSISTENT)) {
                            newArr[i] = prop.targetType!!.idProp!!.id
                        }
                    }
                    arr = newArr
                }
                targetIdPropIds = arr
            }
            return arr
        }
    }

    private companion object {

        private val EMPTY_PROP_IDS: Array<PropId?> = arrayOfNulls(0)
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeCast(value: Any?): T = value as T
