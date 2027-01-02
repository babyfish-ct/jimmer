package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.immutableTypeKClass
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior

/**
 * Common filter registry. It stores filters by type/property and answers
 * metadata queries without requiring a query engine or database connection.
 */
class SimpleFilters : Filters {

    private val typeFilters = mutableMapOf<String, Filter<Props>>()
    private val targetFilters = mutableMapOf<String, Filter<Props>>()
    private val logicalDeletedFilters = mutableMapOf<ImmutableType, Filter<Props>>()
    private val parameterMapRefs = mutableMapOf<String, Ref<PlatformSortedMap<String, Any>?>?>()
    private val targetParameterMapRefs = mutableMapOf<String, Ref<PlatformSortedMap<String, Any>?>?>()
    private val typeBehaviors = mutableMapOf<ImmutableType, LogicalDeletedBehavior>()
    private val propBehaviors = mutableMapOf<ImmutableProp, LogicalDeletedBehavior>()

    fun register(type: ImmutableType, filter: Filter<Props>): SimpleFilters = apply {
        typeFilters[typeKey(type)] = filter
    }

    fun register(type: PlatformClass<*>, filter: Filter<Props>): SimpleFilters = apply {
        typeFilters[type.getName()] = filter
    }

    fun registerTarget(prop: ImmutableProp, filter: Filter<Props>): SimpleFilters = apply {
        targetFilters[targetKey(prop)] = filter
    }

    fun registerTarget(prop: TypedProp.Association<*, *>, filter: Filter<Props>): SimpleFilters =
        registerTarget(prop.unwrap(), filter)

    fun registerLogicalDeleted(type: ImmutableType, filter: Filter<Props>): SimpleFilters = apply {
        logicalDeletedFilters[type] = filter
    }

    fun registerParameterMapRef(
        type: ImmutableType,
        ref: Ref<PlatformSortedMap<String, Any>?>?
    ): SimpleFilters = apply {
        parameterMapRefs[typeKey(type)] = ref
    }

    override fun getFilter(type: PlatformClass<*>, shardingOnly: Boolean): Filter<Props>? =
        if (shardingOnly) null else typeFilters[type.getName()]

    override fun getFilter(type: ImmutableType, shardingOnly: Boolean): Filter<Props>? =
        if (shardingOnly) null else typeFilters[typeKey(type)]

    override fun getTargetFilter(prop: ImmutableProp, shardingOnly: Boolean): Filter<Props>? =
        if (shardingOnly) null else targetFilters[targetKey(prop)]

    override fun getTargetFilter(prop: TypedProp.Association<*, *>, shardingOnly: Boolean): Filter<Props>? =
        getTargetFilter(prop.unwrap(), shardingOnly)

    override fun getLogicalDeletedFilter(type: ImmutableType): Filter<Props>? =
        logicalDeletedFilters[type]

    override fun getParameterMapRef(type: PlatformClass<*>): Ref<PlatformSortedMap<String, Any>?>? =
        parameterMapRefs[type.getName()]

    override fun getParameterMapRef(type: ImmutableType): Ref<PlatformSortedMap<String, Any>?>? =
        parameterMapRefs[typeKey(type)]

    fun registerTargetParameterMapRef(
        prop: ImmutableProp,
        ref: Ref<PlatformSortedMap<String, Any>?>?
    ): SimpleFilters = apply {
        targetParameterMapRefs[targetKey(prop)] = ref
    }

    override fun getTargetParameterMapRef(prop: ImmutableProp): Ref<PlatformSortedMap<String, Any>?>? =
        targetParameterMapRefs[targetKey(prop)]

    override fun getTargetParameterMapRef(
        prop: TypedProp.Association<*, *>
    ): Ref<PlatformSortedMap<String, Any>?>? = getTargetParameterMapRef(prop.unwrap())

    fun registerBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): SimpleFilters = apply {
        typeBehaviors[type] = behavior
    }

    fun registerBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): SimpleFilters = apply {
        propBehaviors[prop] = behavior
    }

    override fun getBehavior(type: ImmutableType): LogicalDeletedBehavior =
        typeBehaviors[type] ?: LogicalDeletedBehavior.DEFAULT

    override fun getBehavior(prop: ImmutableProp): LogicalDeletedBehavior =
        propBehaviors[prop] ?: getBehavior(prop.declaringType)

    private fun typeKey(type: ImmutableType): String =
        platformClassOf(immutableTypeKClass(type)).getName()

    private fun targetKey(prop: ImmutableProp): String =
        typeKey(prop.declaringType) + "#" + prop.name
}
