package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.filter.impl.FilterManager
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior

open class FilterConfig(
    filterManager: FilterManager
) {

    private var _filterManager: FilterManager = filterManager

    @OldChain
    open fun setBehavior(behavior: LogicalDeletedBehavior): FilterConfig {
        this._filterManager = _filterManager.setBehavior(behavior)
        return this
    }

    @OldChain
    open fun setBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): FilterConfig {
        this._filterManager = _filterManager.setBehavior(type, behavior)
        return this
    }

    @OldChain
    open fun setBehavior(type: Class<*>, behavior: LogicalDeletedBehavior): FilterConfig {
        this._filterManager = _filterManager.setBehavior(type, behavior)
        return this
    }

    @OldChain
    open fun setBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): FilterConfig {
        this._filterManager = _filterManager.setBehavior(prop, behavior)
        return this
    }

    @OldChain
    open fun setBehavior(prop: TypedProp.Association<*, *>, behavior: LogicalDeletedBehavior): FilterConfig {
        this._filterManager = _filterManager.setBehavior(prop, behavior)
        return this
    }

    @OldChain
    open fun enable(vararg filters: Filter<*>?): FilterConfig {
        this._filterManager = _filterManager.enable(filters.asList())
        return this
    }

    @OldChain
    open fun enable(filters: Collection<Filter<*>?>): FilterConfig {
        this._filterManager = _filterManager.enable(filters)
        return this
    }

    @OldChain
    open fun disable(vararg filters: Filter<*>?): FilterConfig {
        this._filterManager = _filterManager.disable(filters.asList())
        return this
    }

    @OldChain
    open fun disable(filters: Collection<Filter<*>?>): FilterConfig {
        this._filterManager = _filterManager.disable(filters)
        return this
    }

    @OldChain
    open fun enableByTypes(vararg filterTypes: Class<*>): FilterConfig {
        this._filterManager = _filterManager.enableByTypes(filterTypes.asList())
        return this
    }

    @OldChain
    open fun enableByTypes(filterTypes: Collection<Class<*>>): FilterConfig {
        this._filterManager = _filterManager.enableByTypes(filterTypes)
        return this
    }

    @OldChain
    open fun disableByTypes(vararg filterTypes: Class<*>): FilterConfig {
        this._filterManager = _filterManager.disableByTypes(filterTypes.asList())
        return this
    }

    @OldChain
    open fun disableByTypes(filterTypes: Collection<Class<*>>): FilterConfig {
        this._filterManager = _filterManager.disableByTypes(filterTypes)
        return this
    }

    @OldChain
    open fun disableAll(): FilterConfig {
        this._filterManager = _filterManager.disableAll()
        return this
    }

    val filterManager: FilterManager
        get() = _filterManager
}
