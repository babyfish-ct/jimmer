package org.babyfish.jimmer.sql.kt.filter

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.compat.PlatformSortedMap
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

class SimpleKFilters : KFilters {

    private val filterMap = mutableMapOf<KClass<*>, KFilter<Any>>()
    private val targetFilterMap = mutableMapOf<KProperty1<*, *>, KFilter<Any>>()
    private val parameterMapRefs = mutableMapOf<KClass<*>, Ref<PlatformSortedMap<String, Any>?>?>()
    private val targetParameterMapRefs = mutableMapOf<KProperty1<*, *>, Ref<PlatformSortedMap<String, Any>?>?>()
    private val disabledFilters = mutableSetOf<KFilter<*>>()
    private val disabledFilterTypes = mutableSetOf<KClass<*>>()
    private val behaviors = mutableMapOf<ImmutableType, LogicalDeletedBehavior>()
    private val propBehaviors = mutableMapOf<ImmutableProp, LogicalDeletedBehavior>()
    private var defaultBehavior: LogicalDeletedBehavior = LogicalDeletedBehavior.DEFAULT

    fun enable(vararg filters: KFilter<*>?): SimpleKFilters = apply {
        for (filter in filters) {
            if (filter != null) {
                disabledFilters.remove(filter)
                disabledFilterTypes.remove(filter::class)
            }
        }
    }

    fun disable(vararg filters: KFilter<*>?): SimpleKFilters = apply {
        for (filter in filters) {
            if (filter != null) {
                disabledFilters += filter
            }
        }
    }

    fun enableByTypes(vararg filterTypes: KClass<*>): SimpleKFilters = apply {
        disabledFilterTypes.removeAll(filterTypes.toSet())
    }

    fun disableByTypes(vararg filterTypes: KClass<*>): SimpleKFilters = apply {
        disabledFilterTypes += filterTypes
    }

    fun setBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): SimpleKFilters = apply {
        behaviors[type] = behavior
    }

    fun setBehavior(type: KClass<*>, behavior: LogicalDeletedBehavior): SimpleKFilters =
        setBehavior(ImmutableType.get(type), behavior)

    fun setBehavior(behavior: LogicalDeletedBehavior): SimpleKFilters = apply {
        defaultBehavior = behavior
    }

    fun getBehavior(type: ImmutableType): LogicalDeletedBehavior =
        behaviors[type] ?: defaultBehavior

    fun setBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): SimpleKFilters = apply {
        propBehaviors[prop] = behavior
    }

    fun getBehavior(prop: ImmutableProp): LogicalDeletedBehavior =
        propBehaviors[prop] ?: getBehavior(prop.declaringType)

    fun <T : Any> register(type: KClass<T>, filter: KFilter<T>): SimpleKFilters {
        filterMap[type] = filter as KFilter<Any>
        return this
    }

    fun <T : Any> registerTarget(prop: KProperty1<*, T?>, filter: KFilter<T>): SimpleKFilters {
        targetFilterMap[prop] = filter as KFilter<Any>
        return this
    }

    fun registerParameterMapRef(
        type: KClass<*>,
        ref: Ref<PlatformSortedMap<String, Any>?>?
    ): SimpleKFilters {
        parameterMapRefs[type] = ref
        return this
    }

    fun registerTargetParameterMapRef(
        prop: KProperty1<*, *>,
        ref: Ref<PlatformSortedMap<String, Any>?>?
    ): SimpleKFilters {
        targetParameterMapRefs[prop] = ref
        return this
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getFilter(type: KClass<T>, shardingOnly: Boolean): KFilter<T>? {
        val filter = filterMap[type] ?: return null
        if (filter in disabledFilters || filter::class in disabledFilterTypes) {
            return null
        }
        if (shardingOnly && filter !is KShardingFilter<*>) {
            return null
        }
        return filter as KFilter<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getTargetFilter(prop: KProperty1<*, T?>, shardingOnly: Boolean): KFilter<T>? {
        val filter = targetFilterMap[prop] ?: return null
        if (filter in disabledFilters || filter::class in disabledFilterTypes) {
            return null
        }
        if (shardingOnly && filter !is KShardingFilter<*>) {
            return null
        }
        return filter as KFilter<T>
    }

    override fun getParameterMapRef(type: KClass<*>): Ref<PlatformSortedMap<String, Any>?>? =
        parameterMapRefs[type]

    override fun getTargetParameterMapRef(prop: KProperty1<*, *>): Ref<PlatformSortedMap<String, Any>?>? =
        targetParameterMapRefs[prop]
}
