package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import java.util.SortedMap

interface Filters {

    fun getFilter(type: Class<*>): Filter<Props>? =
        getFilter(type, false)

    fun getFilter(type: ImmutableType): Filter<Props>? =
        getFilter(type, false)

    fun getTargetFilter(prop: ImmutableProp): Filter<Props>? =
        getTargetFilter(prop, false)

    fun getTargetFilter(prop: TypedProp.Association<*, *>): Filter<Props>? =
        getTargetFilter(prop, false)

    fun getFilter(type: Class<*>, shardingOnly: Boolean): Filter<Props>?

    fun getFilter(type: ImmutableType, shardingOnly: Boolean): Filter<Props>?

    fun getTargetFilter(prop: ImmutableProp, shardingOnly: Boolean): Filter<Props>?

    fun getTargetFilter(prop: TypedProp.Association<*, *>, shardingOnly: Boolean): Filter<Props>?

    fun getLogicalDeletedFilter(type: ImmutableType): Filter<Props>?

    /**
     * Returns the reference wrapper of parameterMap
     * @param type The filtered type
     * @return
     * - If the `Ref` itself is null, means there is a filter but not cacheable filter
     * - If the `Ref` itself is not null, there is no filter or there is a cacheable filter
     */
    fun getParameterMapRef(type: Class<*>): Ref<SortedMap<String, Any>?>?

    /**
     * Returns the reference wrapper of parameterMap
     * @param type The filtered type
     * @return
     * - If the `Ref` itself is null, means there is a filter but not cacheable filter
     * - If the `Ref` itself is not null, there is no filter or there is a cacheable filter
     */
    fun getParameterMapRef(type: ImmutableType): Ref<SortedMap<String, Any>?>?

    /**
     * Returns the reference wrapper of parameterMap
     * @param prop The property associates the filtered type
     * @return
     * - If the `Ref` itself is null, means there is a filter but not cacheable filter
     * - If the `Ref` itself is not null, there is no filter or there is a cacheable filter
     */
    fun getTargetParameterMapRef(prop: ImmutableProp): Ref<SortedMap<String, Any>?>?

    /**
     * Returns the reference wrapper of parameterMap
     * @param prop The property associates the filtered type
     * @return
     * - If the `Ref` itself is null, means there is a filter but not cacheable filter
     * - If the `Ref` itself is not null, there is no filter or there is a cacheable filter
     */
    fun getTargetParameterMapRef(prop: TypedProp.Association<*, *>): Ref<SortedMap<String, Any>?>?

    fun getBehavior(type: ImmutableType): LogicalDeletedBehavior

    fun getBehavior(prop: ImmutableProp): LogicalDeletedBehavior
}
