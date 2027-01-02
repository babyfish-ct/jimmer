package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.KeyMatcher
import org.babyfish.jimmer.meta.MappedId
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.HashSet
import java.util.TreeMap
import java.util.function.Predicate

class Shape private constructor(
    val type: ImmutableType,
    val getters: List<PropertyGetter>
) {

    private val hash: Int = getters.hashCode()

    private var cachedGetterMap: Map<ImmutableProp, List<PropertyGetter>>? = null

    private var getterSet: Set<PropertyGetter>? = null

    private var cachedColumnDefinitionGetters: List<PropertyGetter>? = null

    private var isIdOnlyCache: Boolean? = null

    fun withId(sqlClient: JSqlClientImplementor): Shape {
        if (idGetters.isNotEmpty()) {
            return this
        }
        val newGetters = ArrayList<PropertyGetter>(
            PropertyGetter.propertyGetters(sqlClient, type.idProp)
        )
        newGetters.addAll(getters)
        return Shape(type, newGetters)
    }

    val isIdOnly: Boolean
        get() {
            val cached = isIdOnlyCache
            if (cached != null) {
                return cached
            }
            var hasId = false
            var hasNonId = false
            for (getter in getters) {
                if (getter.prop().isId) {
                    hasId = true
                } else {
                    hasNonId = true
                    break
                }
            }
            val result = hasId && !hasNonId
            isIdOnlyCache = result
            return result
        }

    fun isWild(keyProps: Set<ImmutableProp>?): Boolean {
        for (getter in getters) {
            if (getter.prop().isId) {
                return false
            }
            if (keyProps != null && keyProps.contains(getter.prop())) {
                return false
            }
        }
        return true
    }

    val getterMap: Map<ImmutableProp, List<PropertyGetter>>
        get() {
            val cached = cachedGetterMap
            if (cached != null) {
                return cached
            }
            val map = TreeMap<ImmutableProp, MutableList<PropertyGetter>>(compareBy { it.name })
            for (getter in getters) {
                map.getOrPut(getter.prop()) { ArrayList() }.add(getter)
            }
            for (entry in map.entries) {
                entry.setValue(Collections.unmodifiableList(entry.value))
            }
            val result: Map<ImmutableProp, List<PropertyGetter>> =
                Collections.unmodifiableMap<ImmutableProp, List<PropertyGetter>>(map)
            cachedGetterMap = result
            return result
        }

    val columnDefinitionGetters: List<PropertyGetter>
        get() {
            val cached = cachedColumnDefinitionGetters
            if (cached != null) {
                return cached
            }
            val result = ArrayList<PropertyGetter>()
            for (getter in getters) {
                if (getter.prop().isColumnDefinition) {
                    result.add(getter)
                }
            }
            cachedColumnDefinitionGetters = result
            return result
        }

    val idGetters: List<PropertyGetter>
        get() = propertyGetters(type.idProp)

    val versionGetter: PropertyGetter?
        get() {
            val items = propertyGetters(type.versionProp)
            return if (items.isEmpty()) null else items[0]
        }

    fun propertyGetters(prop: ImmutableProp?): List<PropertyGetter> {
        val items = if (prop == null) null else getterMap[prop]
        return items ?: emptyList()
    }

    fun contains(getter: PropertyGetter): Boolean {
        var set = getterSet
        if (set == null) {
            set = HashSet(getters)
            getterSet = set
        }
        return set.contains(getter)
    }

    fun group(keyMatcher: KeyMatcher): KeyMatcher.Group? =
        group(keyMatcher, emptySet())

    fun group(keyMatcher: KeyMatcher, implicitProps: Collection<ImmutableProp>): KeyMatcher.Group? {
        val props = ArrayList<ImmutableProp>(getters.size)
        for (getter in getters) {
            props.add(getter.prop())
        }
        props.addAll(implicitProps)
        return keyMatcher.match(props)
    }

    fun keyProps(keyMatcher: KeyMatcher): Set<ImmutableProp> =
        keyProps(keyMatcher, emptySet())

    fun keyProps(
        keyMatcher: KeyMatcher,
        implicitProps: Collection<ImmutableProp>
    ): Set<ImmutableProp> {
        val group = group(keyMatcher, implicitProps) ?: return emptySet()
        return group.props
    }

    override fun hashCode(): Int = hash

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is Shape) {
            return false
        }
        return hash == other.hash && getters == other.getters
    }

    override fun toString(): String {
        val builder = StringBuilder()
        builder.append('[')
        var addComma = false
        for (getter in getters) {
            if (addComma) {
                builder.append(", ")
            } else {
                addComma = true
            }
            builder.append(getter)
        }
        builder.append(']')
        return builder.toString()
    }

    companion object {

        @JvmStatic
        fun of(
            sqlClient: JSqlClientImplementor,
            spi: ImmutableSpi,
            propFilter: Predicate<ImmutableProp>?
        ): Shape =
            of(sqlClient, spi.__type(), spi, propFilter)

        @JvmStatic
        fun of(
            sqlClient: JSqlClientImplementor,
            type: ImmutableType,
            spi: ImmutableSpi?,
            propFilter: Predicate<ImmutableProp>?
        ): Shape =
            Shape(
                type,
                PropertyGetter.entityGetters(
                    sqlClient,
                    type,
                    spi,
                    withoutMappedIdProps(type, propFilter)
                )
            )

        @JvmStatic
        fun fullOf(sqlClient: JSqlClientImplementor, type: Class<*>): Shape {
            val immutableType = ImmutableType.get(type)
            return Shape(
                immutableType,
                PropertyGetter.entityGetters(
                    sqlClient,
                    immutableType,
                    null,
                    withoutMappedIdProps(immutableType, null)
                )
            )
        }

        private fun withoutMappedIdProps(
            type: ImmutableType,
            propFilter: Predicate<ImmutableProp>?
        ): Predicate<ImmutableProp>? {
            val mappedIds = type.mappedIds
            if (mappedIds.isEmpty()) {
                return propFilter
            }
            val mappedIdProps = HashSet<ImmutableProp>(mappedIds.size)
            for (mappedId in mappedIds) {
                mappedIdProps.add(mappedId.prop)
            }
            if (propFilter == null) {
                return Predicate<ImmutableProp> { prop -> !mappedIdProps.contains(prop) }
            }
            return Predicate<ImmutableProp> { prop ->
                !mappedIdProps.contains(prop) && propFilter.test(prop)
            }
        }
    }
}
