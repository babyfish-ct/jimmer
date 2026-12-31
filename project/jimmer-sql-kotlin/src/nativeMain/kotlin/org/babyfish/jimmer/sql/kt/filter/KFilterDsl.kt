package org.babyfish.jimmer.sql.kt.filter

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import kotlin.reflect.KClass

class KFilterDsl internal constructor(
    private val filters: SimpleKFilters
) {
    val filterManager: SimpleKFilters
        get() = filters

    fun <T : Any> register(type: KClass<T>, filter: KFilter<T>): KFilterDsl = apply {
        filters.register(type, filter)
    }

    fun <T : Any> registerTarget(prop: kotlin.reflect.KProperty1<*, T?>, filter: KFilter<T>): KFilterDsl = apply {
        filters.registerTarget(prop, filter)
    }

    fun setBehavior(behavior: LogicalDeletedBehavior): KFilterDsl = apply {
        filters.setBehavior(behavior)
    }

    fun setBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): KFilterDsl = apply {
        filters.setBehavior(type, behavior)
    }

    fun setBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): KFilterDsl = apply {
        filters.setBehavior(prop, behavior)
    }

    fun setBehavior(type: KClass<*>, behavior: LogicalDeletedBehavior): KFilterDsl = apply {
        filters.setBehavior(type, behavior)
    }

    fun enable(vararg filters: KFilter<*>?): KFilterDsl = apply {
        this.filters.enable(*filters)
    }

    fun enable(filters: Collection<KFilter<*>?>): KFilterDsl = apply {
        this.filters.enable(*filters.toTypedArray())
    }

    fun disable(vararg filters: KFilter<*>?): KFilterDsl = apply {
        this.filters.disable(*filters)
    }

    fun disable(filters: Collection<KFilter<*>?>): KFilterDsl = apply {
        this.filters.disable(*filters.toTypedArray())
    }

    fun enableByTypes(vararg filterTypes: KClass<*>): KFilterDsl = apply {
        filters.enableByTypes(*filterTypes)
    }

    fun enableByTypes(filterTypes: Collection<KClass<*>>): KFilterDsl = apply {
        filters.enableByTypes(*filterTypes.toTypedArray())
    }

    fun disableByTypes(vararg filterTypes: KClass<*>): KFilterDsl = apply {
        filters.disableByTypes(*filterTypes)
    }

    fun disableByTypes(filterTypes: Collection<KClass<*>>): KFilterDsl = apply {
        filters.disableByTypes(*filterTypes.toTypedArray())
    }
}
