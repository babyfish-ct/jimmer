package org.babyfish.jimmer.sql.filter.impl

import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.filter.CacheableFilter
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.FilterArgs
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import java.util.Collections
import java.util.HashMap
import java.util.SortedMap

open class LogicalDeletedFilterProvider(
    private val defaultBehavior: LogicalDeletedBehavior,
    private val typeBehaviorMap: Map<ImmutableType, LogicalDeletedBehavior>,
    private val propBehaviorMap: Map<ImmutableProp, LogicalDeletedBehavior>,
    private val microServiceName: String?
) {

    private val typeCache: TypeCache<Filter<Props>?> =
        TypeCache<Filter<Props>?>({ createTypeProvider(it) }, true)

    private val propCache: PropCache<Filter<Props>?> =
        PropCache<Filter<Props>?>({ createPropProvider(it) }, true)

    open fun get(type: ImmutableType): Filter<Props>? =
        typeCache.get(type)

    open fun get(prop: ImmutableProp): Filter<Props>? =
        propCache.get(prop)

    open fun toBehavior(behavior: LogicalDeletedBehavior): LogicalDeletedFilterProvider {
        if (defaultBehavior == behavior) {
            return this
        }
        return LogicalDeletedFilterProvider(
            behavior,
            typeBehaviorMap,
            propBehaviorMap,
            microServiceName
        )
    }

    open fun toBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): LogicalDeletedFilterProvider {
        if (type is AssociationType) {
            return toBehavior(type.baseProp, behavior)
        }
        if (typeBehaviorMap[type] == behavior) {
            return this
        }
        val info = type.logicalDeletedInfo
        if (info == null) {
            throw IllegalArgumentException(
                "Cannot set the logical deleted behavior of \"" +
                    type +
                    "\" it does not support logical deletion"
            )
        }
        val map = HashMap(this.typeBehaviorMap)
        map[type] = behavior
        return LogicalDeletedFilterProvider(
            defaultBehavior,
            map,
            propBehaviorMap,
            microServiceName
        )
    }

    open fun toBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): LogicalDeletedFilterProvider {
        if (propBehaviorMap[prop] == behavior) {
            return this
        }
        val mappedBy = prop.mappedBy
        val info = if (mappedBy != null) {
            LogicalDeletedInfo.of(mappedBy)
        } else {
            LogicalDeletedInfo.of(prop)
        }
        if (info == null) {
            throw IllegalArgumentException(
                "Cannot set the logical deleted behavior of \"" +
                    prop +
                    "\" it is based on middle table with logical deletion"
            )
        }
        val map = HashMap(this.propBehaviorMap)
        map[prop] = behavior
        val oppositeProp = prop.opposite
        if (oppositeProp != null) {
            map[oppositeProp] = behavior
        }
        return LogicalDeletedFilterProvider(
            defaultBehavior,
            typeBehaviorMap,
            map,
            microServiceName
        )
    }

    open fun getBehavior(type: ImmutableType): LogicalDeletedBehavior =
        typeBehaviorMap[type] ?: defaultBehavior

    open fun getBehavior(prop: ImmutableProp): LogicalDeletedBehavior =
        propBehaviorMap[prop] ?: defaultBehavior

    private fun createTypeProvider(type: ImmutableType): Filter<Props>? {
        val info = type.logicalDeletedInfo ?: return null
        val behavior = typeBehaviorMap[type] ?: defaultBehavior
        return when (behavior) {
            LogicalDeletedBehavior.IGNORED -> IgnoredFilter(info)
            LogicalDeletedBehavior.REVERSED -> ReversedFilter(info)
            LogicalDeletedBehavior.DEFAULT -> DefaultFilter(info)
        }
    }

    private fun createPropProvider(prop: ImmutableProp): Filter<Props>? {
        val info = LogicalDeletedInfo.of(prop) ?: return null
        val behavior = propBehaviorMap[prop] ?: defaultBehavior
        return when (behavior) {
            LogicalDeletedBehavior.IGNORED -> IgnoredFilter(info)
            LogicalDeletedBehavior.REVERSED -> ReversedFilter(info)
            LogicalDeletedBehavior.DEFAULT -> DefaultFilter(info)
        }
    }

    interface Internal

    class DefaultFilter(
        protected val info: LogicalDeletedInfo
    ) : CacheableFilter<Props>, FilterWrapper, Internal {

        override val filterType: Class<*>
            get() = javaClass

        override val immutableType: ImmutableType
            get() = info.prop.declaringType

        override fun filter(args: FilterArgs<Props>?) {
            val a = args!!
            val expr: PropExpression<Any?> = a.getTable().get<Any?>(info.prop.name)
            val action = info.action
            if (action is LogicalDeletedInfo.Action.Eq) {
                a.where(expr.eq(action.value))
            } else if (action is LogicalDeletedInfo.Action.Ne) {
                a.where(expr.ne(action.value))
            } else if (action is LogicalDeletedInfo.Action.IsNull) {
                a.where(expr.isNull())
            } else if (action is LogicalDeletedInfo.Action.IsNotNull) {
                a.where(expr.isNotNull())
            }
        }

        override val parameters: SortedMap<String, Any>?
            get() = Collections.emptySortedMap<String, Any>()

        override fun isAffectedBy(e: EntityEvent<*>): Boolean =
            e.isChanged(info.prop)
    }

    open class IgnoredFilter(
        protected val info: LogicalDeletedInfo
    ) : Filter<Props>, FilterWrapper, Internal {

        override val filterType: Class<*>
            get() = javaClass

        override val immutableType: ImmutableType
            get() = info.prop.declaringType

        override fun filter(args: FilterArgs<Props>?) {}
    }

    private class ReversedFilter(
        protected val info: LogicalDeletedInfo
    ) : Filter<Props>, FilterWrapper, Internal {

        override val filterType: Class<*>
            get() = javaClass

        override val immutableType: ImmutableType
            get() = info.prop.declaringType

        override fun filter(args: FilterArgs<Props>?) {
            val a = args!!
            val expr: PropExpression<Any?> = a.getTable().get<Any?>(info.prop.name)
            val action = info.action.reversed()
            if (action is LogicalDeletedInfo.Action.Eq) {
                a.where(expr.eq(action.value))
            } else if (action is LogicalDeletedInfo.Action.Ne) {
                a.where(expr.ne(action.value))
            } else if (action is LogicalDeletedInfo.Action.IsNull) {
                a.where(expr.isNull())
            } else if (action is LogicalDeletedInfo.Action.IsNotNull) {
                a.where(expr.isNotNull())
            }
        }
    }
}
