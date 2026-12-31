package org.babyfish.jimmer.sql.filter.impl

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.PropsFor
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.cache.CachesImpl
import org.babyfish.jimmer.sql.cache.spi.PropCacheInvalidators
import org.babyfish.jimmer.sql.di.AopProxyProvider
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.impl.BackRefIds
import org.babyfish.jimmer.sql.event.impl.EvictContext
import org.babyfish.jimmer.sql.filter.*
import org.babyfish.jimmer.sql.runtime.ConnectionManager
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.HashSet
import java.util.LinkedHashSet
import java.util.LinkedList
import java.util.SortedMap
import java.util.TreeMap

open class FilterManager : Filters {

    private val aopProxyProvider: AopProxyProvider?
    private val provider: LogicalDeletedFilterProvider
    private val allFilters: Set<Filter<*>>
    private val disabledFilters: Set<Filter<*>>
    private val filterMap: Map<String, List<Filter<Props>>>
    private val allCacheableFilterMap: Map<String, List<CacheableFilter<Props>>>

    private val cache: TypeCache<Filter<Props>?> =
        TypeCache<Filter<Props>?>({ create(it) }, true)

    private val shardingOnlyCache: TypeCache<Filter<Props>?> =
        TypeCache<Filter<Props>?>({ createShardingOnly(it) }, true)

    private val allCacheableCache: TypeCache<List<CacheableFilter<Props>>> =
        TypeCache<List<CacheableFilter<Props>>>({ createAllCacheable(it) }, false)

    private var _sqlClient: JSqlClientImplementor? = null

    @Suppress("UNCHECKED_CAST")
    constructor(
        aopProxyProvider: AopProxyProvider?,
        provider: LogicalDeletedFilterProvider,
        filters: List<Filter<*>>,
        disabledFilters: Collection<Filter<*>?>
    ) {
        this.aopProxyProvider = aopProxyProvider
        this.provider = provider
        this.allFilters = standardFilters(filters)
        this.disabledFilters = standardDisabledFilters(null, disabledFilters, this.allFilters)
        this.filterMap = filterMap(this.allFilters, this.disabledFilters)
        this.allCacheableFilterMap = filterMap(
            this.allFilters.filter { it is CacheableFilter<*> },
            Collections.emptyList<Filter<*>>()
        ) as Map<String, List<CacheableFilter<Props>>>
    }

    private constructor(
        aopProxyProvider: AopProxyProvider?,
        provider: LogicalDeletedFilterProvider,
        filters: Set<Filter<*>>,
        disabledFilters: Set<Filter<*>>,
        filterMap: Map<String, List<Filter<Props>>>,
        allCacheableFilterMap: Map<String, List<CacheableFilter<Props>>>
    ) {
        this.aopProxyProvider = aopProxyProvider
        this.provider = provider
        this.allFilters = filters
        this.disabledFilters = disabledFilters
        this.filterMap = filterMap
        this.allCacheableFilterMap = allCacheableFilterMap
    }

    override fun getFilter(type: Class<*>, shardingOnly: Boolean): Filter<Props>? =
        getFilter(ImmutableType.get(type), shardingOnly)

    override fun getFilter(type: ImmutableType, shardingOnly: Boolean): Filter<Props>? =
        if (shardingOnly) shardingOnlyCache.get(type) else cache.get(type)

    override fun getTargetFilter(prop: TypedProp.Association<*, *>, shardingOnly: Boolean): Filter<Props>? =
        getTargetFilter(prop.unwrap(), shardingOnly)

    override fun getTargetFilter(prop: ImmutableProp, shardingOnly: Boolean): Filter<Props>? {
        val targetType: ImmutableType? = prop.targetType
        if (targetType == null || targetType.isEmbeddable) {
            throw IllegalArgumentException(
                "`" +
                    prop +
                    "` is not association property"
            )
        }
        return getFilter(targetType, shardingOnly)
    }

    override fun getLogicalDeletedFilter(type: ImmutableType): Filter<Props>? {
        val filter = provider.get(type) ?: return null
        if (filter is CacheableFilter<*>) {
            return ExportedCacheableFilter(
                type,
                Collections.singletonList(filter as CacheableFilter<Props>)
            )
        }
        return ExportedFilter(Collections.singletonList(filter))
    }

    override fun getParameterMapRef(type: Class<*>): Ref<SortedMap<String, Any>?>? =
        getParameterMapRef(ImmutableType.get(type))

    override fun getParameterMapRef(type: ImmutableType): Ref<SortedMap<String, Any>?>? {
        val filter = getFilter(type) ?: return Ref.empty()
        if (filter is CacheableFilter<*>) {
            return Ref.of((filter as CacheableFilter<Props>).parameters)
        }
        return null
    }

    override fun getTargetParameterMapRef(prop: ImmutableProp): Ref<SortedMap<String, Any>?>? {
        val filter = getTargetFilter(prop) ?: return Ref.empty()
        if (filter is CacheableFilter<*>) {
            return Ref.of(
                standardParameterMap((filter as CacheableFilter<Props>).parameters)
            )
        }
        return null
    }

    override fun getTargetParameterMapRef(prop: TypedProp.Association<*, *>): Ref<SortedMap<String, Any>?>? =
        getTargetParameterMapRef(prop.unwrap())

    open fun setBehavior(behavior: LogicalDeletedBehavior): FilterManager {
        val newProvider = provider.toBehavior(behavior)
        if (newProvider === provider) {
            return this
        }
        return FilterManager(
            aopProxyProvider,
            newProvider,
            allFilters,
            disabledFilters,
            filterMap,
            allCacheableFilterMap
        )
    }

    open fun setBehavior(type: ImmutableType, behavior: LogicalDeletedBehavior): FilterManager =
        FilterManager(
            aopProxyProvider,
            provider.toBehavior(type, behavior),
            allFilters,
            disabledFilters,
            filterMap,
            allCacheableFilterMap
        )

    open fun setBehavior(type: Class<*>, behavior: LogicalDeletedBehavior): FilterManager =
        setBehavior(ImmutableType.get(type), behavior)

    open fun setBehavior(prop: ImmutableProp, behavior: LogicalDeletedBehavior): FilterManager =
        FilterManager(
            aopProxyProvider,
            provider.toBehavior(prop, behavior),
            allFilters,
            disabledFilters,
            filterMap,
            allCacheableFilterMap
        )

    open fun setBehavior(prop: TypedProp.Association<*, *>, behavior: LogicalDeletedBehavior): FilterManager =
        setBehavior(prop.unwrap(), behavior)

    open fun enable(filters: Collection<Filter<*>?>): FilterManager {
        if (filters.isEmpty()) {
            return this
        }
        val disabledSet = HashSet(disabledFilters)
        for (filter in filters) {
            val unwrapped = unwrap(filter)
            if (unwrapped != null) {
                disabledSet.remove(unwrapped)
            }
        }
        if (disabledSet.size == disabledFilters.size) {
            return this
        }
        return FilterManager(
            aopProxyProvider,
            provider,
            allFilters,
            disabledSet,
            filterMap(allFilters, disabledSet),
            allCacheableFilterMap
        )
    }

    open fun disable(filters: Collection<Filter<*>?>): FilterManager {
        if (filters.isEmpty()) {
            return this
        }
        val disabledSet = standardDisabledFilters(disabledFilters, filters, this.allFilters)
        if (disabledSet.size == disabledFilters.size) {
            return this
        }
        return FilterManager(
            aopProxyProvider,
            provider,
            allFilters,
            disabledSet,
            filterMap(allFilters, disabledSet),
            allCacheableFilterMap
        )
    }

    open fun enableByTypes(filterTypes: Collection<Class<*>>): FilterManager {
        if (filterTypes.isEmpty()) {
            return this
        }
        val deltaSet = ArrayList<Filter<*>>()
        for (filter in disabledFilters) {
            var matched = false
            for (expectedType in filterTypes) {
                val actualType: Class<*> = if (filter is FilterWrapper) {
                    (filter as FilterWrapper).filterType
                } else {
                    filter.javaClass
                }
                if (expectedType.isAssignableFrom(actualType)) {
                    matched = true
                    break
                }
            }
            if (matched) {
                deltaSet.add(filter)
            }
        }
        return enable(deltaSet)
    }

    open fun disableByTypes(filterTypes: Collection<Class<*>>): FilterManager {
        if (filterTypes.isEmpty()) {
            return this
        }
        val deltaSet = ArrayList<Filter<*>>()
        for (filter in allFilters) {
            var matched = false
            for (expectedType in filterTypes) {
                val actualType: Class<*> = if (filter is FilterWrapper) {
                    (filter as FilterWrapper).filterType
                } else {
                    filter.javaClass
                }
                if (expectedType.isAssignableFrom(actualType)) {
                    matched = true
                    break
                }
            }
            if (matched) {
                deltaSet.add(filter)
            }
        }
        return disable(deltaSet)
    }

    open fun disableAll(): FilterManager =
        disable(allFilters)

    open fun initialize(sqlClient: JSqlClientImplementor) {
        if (this._sqlClient != null) {
            throw IllegalStateException("The filter manager has been initialized")
        }
        if (sqlClient.connectionManager === ConnectionManager.EXTERNAL_ONLY) {
            for (filter in allFilters) {
                if (filter is CacheableFilter<*>) {
                    throw IllegalStateException(
                        "The ConnectionManager of SqlClient must be configured " +
                            "when \"" +
                            CacheableFilter::class.java.name +
                            "\" is used"
                    )
                }
            }
        }
        this._sqlClient = sqlClient
        onInitialized()
    }

    open fun contains(type: ImmutableType): Boolean {
        for (t in type.allTypes) {
            if (filterMap.containsKey(t.toString())) {
                // No matter enabled or disabled
                return true
            }
        }
        return false
    }

    open fun hasUserFilters(): Boolean =
        filterMap.isNotEmpty()

    open fun getFiltersAffectNullity(prop: ImmutableProp): Set<Filter<*>> {
        if (!prop.isReference(TargetLevel.ENTITY)) {
            return Collections.emptySet()
        }
        val targetType: ImmutableType? = prop.targetType
        if (prop.declaringType == targetType) {
            return Collections.emptySet()
        }
        if (targetType == null || provider.get(targetType) != null) {
            return Collections.emptySet()
        }
        val resultFilters = LinkedHashSet<Filter<*>>()
        val allowedFilters = HashSet<Filter<Props>>()
        for (t in prop.declaringType.allTypes) {
            val filters = filterMap[t.toString()] ?: continue
            for (filter in filters) {
                if (filter is AssociationIntegrityAssuranceFilter<*>) {
                    allowedFilters.addAll(filters)
                }
            }
        }
        for (t in targetType.allTypes) {
            val filters = filterMap[t.toString()]
            if (filters != null) {
                for (filter in filters) {
                    if (!allowedFilters.contains(filter)) {
                        resultFilters.add(filter)
                    }
                }
            }
        }
        return resultFilters
    }

    private fun create(type: ImmutableType?): Filter<Props>? =
        create(type, false)

    private fun createShardingOnly(type: ImmutableType?): Filter<Props>? =
        create(type, true)

    @Suppress("UNCHECKED_CAST")
    private fun create(type: ImmutableType?, shardingOnly: Boolean): Filter<Props>? {
        val filters = LinkedHashSet<Filter<Props>>()
        if (type != null) {
            val logicalDeletedFilter = provider.get(type)
            if (logicalDeletedFilter != null) {
                filters.add(logicalDeletedFilter)
            }
            for (t in type.allTypes) {
                val list = filterMap[t.toString()]
                if (list != null) {
                    for (filter in list) {
                        if ((!shardingOnly || filter is ShardingFilter<*>) &&
                            !disabledFilters.contains(filter)
                        ) {
                            filters.add(filter)
                        }
                    }
                }
            }
        }
        if (filters.isEmpty()) {
            return null
        }
        for (filter in filters) {
            if (filter !is CacheableFilter<*>) {
                return ExportedFilter(filters)
            }
        }
        return ExportedCacheableFilter(
            type!!,
            filters as Collection<CacheableFilter<Props>>
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun createAllCacheable(type: ImmutableType): List<CacheableFilter<Props>> {
        val filters = ArrayList<CacheableFilter<Props>>()
        for (t in type.allTypes) {
            var list: MutableList<CacheableFilter<Props>>? =
                allCacheableFilterMap[t.toString()] as MutableList<CacheableFilter<Props>>?
            val logicalDeletedFilter = provider.get(type)
            if (logicalDeletedFilter is CacheableFilter<*>) {
                if (list == null) {
                    list = ArrayList()
                }
                list.add(logicalDeletedFilter as CacheableFilter<Props>)
            }
            if (list != null) {
                for (filter in list) {
                    if (!disabledFilters.contains(filter)) {
                        filters.add(filter)
                    }
                }
            }
        }
        return filters
    }

    private fun onInitialized() {
        for (filter in allFilters) {
            if (filter is CacheableFilter<*>) {
                (filter as CacheableFilter<Props>).initialize(sqlClient())
            }
        }
        val caches = sqlClient().caches as CachesImpl
        for (type in caches.objectCacheMap.keys) {
            val filters = allCacheableCache.get(type)
            if (filters.isNotEmpty() &&
                PropCacheInvalidators.isGetAffectedSourceIdsOverridden(
                    filters,
                    EntityEvent::class.java,
                    aopProxyProvider
                )
            ) {
                sqlClient().triggers.addEntityListener { e ->
                    EvictContext.execute {
                        handleOtherChange(type, filters, e)
                    }
                }
            }
            if (filters.isNotEmpty() &&
                PropCacheInvalidators.isGetAffectedSourceIdsOverridden(
                    filters,
                    AssociationEvent::class.java,
                    aopProxyProvider
                )
            ) {
                sqlClient().triggers.addAssociationListener { e ->
                    EvictContext.execute {
                        handleOtherChange(type, filters, e)
                    }
                }
            }
        }
        for (prop in caches.propCacheMap.keys) {
            if (prop.isAssociation(TargetLevel.PERSISTENT)) {
                val targetType = prop.targetType
                val filters = allCacheableCache.get(targetType)
                if (filters.isNotEmpty()) {
                    sqlClient().triggers.addEntityListener(targetType) { e ->
                        handleTargetChange(prop, filters, e)
                    }
                }
            }
        }
    }

    private fun handleTargetChange(
        prop: ImmutableProp,
        filters: List<CacheableFilter<Props>>,
        e: EntityEvent<*>
    ) {
        if (e.isEvict) {
            return
        }
        var affected = false
        for (filter in filters) {
            if (filter.isAffectedBy(e)) {
                affected = true
                break
            }
        }
        if (!affected) {
            return
        }
        if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            val mappedBy = prop.mappedBy
            if (mappedBy != null && mappedBy.isColumnDefinition) {
                val oe = e.oldEntity as ImmutableSpi?
                val ne = e.newEntity as ImmutableSpi?
                if (oe == null || ne == null) {
                    return
                }
                val unchangedParentRef: Ref<ImmutableSpi> =
                    e.getUnchangedRef<ImmutableSpi>(mappedBy) ?: return
                val unchangedParent: ImmutableSpi =
                    unchangedParentRef.value ?: return
                val parentIdProp = mappedBy.targetType.idProp
                val parentId = ImmutableObjects.get(unchangedParent, parentIdProp)
                sqlClient().triggers.fireAssociationEvict(prop, parentId, e.connection, e.reason)
                return
            }
        }
        val backRefIds = BackRefIds.findBackRefIds(sqlClient(), prop, e.id, e.connection)
        for (backRefId in backRefIds) {
            sqlClient().triggers.fireAssociationEvict(prop, backRefId, e.connection, e.reason)
        }
    }

    private fun handleOtherChange(
        type: ImmutableType,
        filters: List<CacheableFilter<Props>>,
        e: EntityEvent<*>
    ) {
        val ctx = EvictContext.get()
        if (ctx != null) {
            ctx.add(e.immutableType, e.id)
        }
        val sourceIds = affectedSourceIds(filters, e)
        if (sourceIds != null) {
            val triggers = sqlClient().triggers
            for (sourceId in sourceIds) {
                triggers.fireEntityEvict(type, sourceId, e.connection)
            }
        }
    }

    private fun handleOtherChange(
        type: ImmutableType,
        filters: List<CacheableFilter<Props>>,
        e: AssociationEvent
    ) {
        val ctx = EvictContext.get()
        if (ctx != null) {
            ctx.add(e.immutableProp, e.sourceId)
        }
        if (ctx != null && !e.isEvict) {
            ctx.disable(e.immutableProp)
        }
        val sourceIds = affectedSourceIds(filters, e)
        if (sourceIds != null) {
            val triggers = sqlClient().triggers
            for (sourceId in sourceIds) {
                triggers.fireEntityEvict(type, sourceId, e.connection)
            }
        }
    }

    open fun getAffectedTypes(allTypes: Collection<ImmutableType>): Set<ImmutableType> {
        val affectTypes = HashSet<ImmutableType>()
        for (type in allTypes) {
            for (upcastType in type.allTypes) {
                if (!affectTypes.contains(upcastType) && filterMap.containsKey(upcastType.toString())) {
                    affectTypes.add(type)
                    break
                }
            }
        }
        return affectTypes
    }

    override fun getBehavior(type: ImmutableType): LogicalDeletedBehavior =
        provider.getBehavior(type)

    override fun getBehavior(prop: ImmutableProp): LogicalDeletedBehavior =
        provider.getBehavior(prop)

    private fun sqlClient(): JSqlClientImplementor =
        _sqlClient!!

    private class ExportedFilter(
        filters: Collection<Filter<Props>>
    ) : Filter<Props>, Exported {

        private val filters = ArrayList(filters)

        override fun filter(args: FilterArgs<Props>?) {
            for (filter in filters) {
                executing(filter) {
                    filter.filter(args)
                }
            }
        }

        override fun isLogicalDeletedFilter(): Boolean =
            filters.size == 1 && filters[0] is LogicalDeletedFilterProvider.DefaultFilter

        override fun toString(): String =
            "ExportedFilter{" +
                "filters=" + filters +
                '}'
    }

    private class ExportedCacheableFilter(
        private val type: ImmutableType,
        filters: Collection<CacheableFilter<Props>>
    ) : CacheableFilter<Props>, Exported {

        private val filters = ArrayList(filters)

        override fun filter(args: FilterArgs<Props>?) {
            for (filter in filters) {
                executing(filter) {
                    filter.filter(args)
                }
            }
        }

        override val parameters: SortedMap<String, Any>?
            get() {
            val map = TreeMap<String, Any>()
            for (filter in filters) {
                val subMap = filter.parameters
                if (subMap == null || subMap.isEmpty()) {
                    continue
                }
                for (e in subMap.entries) {
                    val key: String? = e.key
                    if (key == null || key.isEmpty()) {
                        throw IllegalStateException(
                            "The method `getParameters` of \"" +
                                filter.javaClass.name +
                                "\" cannot map with null or empty key"
                        )
                    }
                    val value = e.value
                    if (value == null) {
                        continue
                    }
                    val conflictValue = map[key]
                    if (conflictValue != null && conflictValue != value) {
                        throw IllegalStateException(
                            "Duplicated parameter key `" +
                                key +
                                "` in filters: " +
                                filters
                        )
                    }
                    map[key] = value
                }
            }
            return map
        }

        override fun isAffectedBy(e: EntityEvent<*>): Boolean {
            if (type.isAssignableFrom(e.immutableType)) {
                for (filter in filters) {
                    if (filter.isAffectedBy(e)) {
                        return true
                    }
                }
            }
            return false
        }

        override fun getAffectedSourceIds(e: EntityEvent<*>): Collection<*>? =
            affectedSourceIds(filters, e)

        override fun getAffectedSourceIds(e: AssociationEvent): Collection<*>? =
            affectedSourceIds(filters, e)

        override fun isLogicalDeletedFilter(): Boolean =
            filters.size == 1 && filters[0] is LogicalDeletedFilterProvider.DefaultFilter

        override fun toString(): String =
            "ExportedCacheableFilter{" +
                "filters=" + filters +
                '}'
    }

    interface Exported {

        fun isLogicalDeletedFilter(): Boolean
    }

    companion object {

        private val EXECUTING_FILTERS_LOCAL: ThreadLocal<LinkedList<Filter<*>>> =
            ThreadLocal()

        @JvmStatic
        fun getImmutableType(filter: Filter<*>): ImmutableType {
            if (filter is FilterWrapper) {
                return (filter as FilterWrapper).immutableType
            }
            val filterClass = filter.javaClass
            val filterTypeArguments = Generics
                .getTypeArguments(filterClass, Filter::class.java)
            if (filterTypeArguments.isEmpty()) {
                throw IllegalStateException(
                    "`" +
                        filterClass.name +
                        "` does not specify the type argument of `" +
                        Filter::class.java.name +
                        "`"
                )
            }
            val propsType: Type = filterTypeArguments[0]
            val propsClass: Class<*> = when (propsType) {
                is Class<*> -> propsType
                is ParameterizedType -> propsType.rawType as Class<*>
                else -> throw IllegalStateException(
                    "`" +
                        filterClass.name +
                        "` is illegal, the type argument of `" +
                        Filter::class.java.name +
                        "` can only be class of parameterized type"
                )
            }
            if (TableEx::class.java.isAssignableFrom(propsClass)) {
                throw IllegalStateException(
                    "`" +
                        filterClass.name +
                        "` is illegal, the type argument of `" +
                        Filter::class.java.name +
                        "` can not be `TableEx`"
                )
            }
            if (Table::class.java.isAssignableFrom(propsClass)) {
                val propsTypeArguments = Generics
                    .getTypeArguments(propsType, Table::class.java)
                if (propsTypeArguments.isEmpty()) {
                    throw IllegalStateException(
                        "`" +
                            filterClass.name +
                            "` does not specify the type argument of `" +
                            Table::class.java.name +
                            "`"
                    )
                }
                val entityType = propsTypeArguments[0]
                if (entityType !is Class<*>) {
                    throw IllegalStateException(
                        "`" +
                            filterClass.name +
                            "` is illegal, the type argument of `" +
                            Table::class.java.name +
                            "` can only be class or interface"
                    )
                }
                return ImmutableType.get(entityType)
            } else if (Props::class.java.isAssignableFrom(propsClass)) {
                if (Props::class.java == propsClass) {
                    throw IllegalStateException(
                        "`" +
                            filterClass.name +
                            "` is illegal, its type argument cannot be `" +
                            propsClass.name +
                            "`"
                    )
                }
                val propsFor = propsClass.getAnnotation(PropsFor::class.java)
                    ?: throw IllegalStateException(
                        "`" +
                            filterClass.name +
                            "` is illegal, the type argument of `" +
                            Props::class.java.name +
                            "` is `" +
                            propsClass.name +
                            "` which is not decorated by `@" +
                            PropsFor::class.java.name +
                            "`"
                    )
                return ImmutableType.get(propsFor.value.java)
            } else {
                throw IllegalStateException(
                    "`" +
                        filterClass.name +
                        "` is illegal, its type argument must inherit `" +
                        Props::class.java.name +
                        "`"
                )
            }
        }

        private fun standardFilters(filters: Collection<Filter<*>?>): Set<Filter<*>> {
            val set = LinkedHashSet<Filter<*>>()
            for (filter in filters) {
                val unwrapped = unwrap(filter)
                if (unwrapped != null && unwrapped !is LogicalDeletedFilterProvider.Internal) {
                    set.add(unwrapped)
                }
            }
            return set
        }

        private fun unwrap(filter: Filter<*>?): Filter<*>? {
            var result = filter
            var o: Any? = filter
            while (o is FilterWrapper) {
                o = (o as FilterWrapper).unwrap()
                if (o is Filter<*>) {
                    result = o
                }
            }
            return result
        }

        @Suppress("UNCHECKED_CAST")
        private fun filterMap(
            filters: Collection<Filter<*>?>,
            disabledFilters: Collection<Filter<*>>
        ): Map<String, List<Filter<Props>>> {
            val map = HashMap<String, MutableList<Filter<Props>>>()
            for (filter in filters) {
                if (filter != null && !disabledFilters.contains(filter)) {
                    val immutableType = getImmutableType(filter)
                    map
                        .computeIfAbsent(immutableType.toString()) { ArrayList<Filter<Props>>() }
                        .add(filter as Filter<Props>)
                }
            }
            return map
        }

        private fun standardDisabledFilters(
            base: Collection<Filter<*>>?,
            more: Collection<Filter<*>?>,
            all: Collection<Filter<*>>
        ): Set<Filter<*>> {
            val set = if (base != null) HashSet(base) else HashSet()
            for (filter in more) {
                val unwrapped = unwrap(filter)
                if (unwrapped != null && unwrapped !is LogicalDeletedFilterProvider.Internal) {
                    set.add(unwrapped)
                }
            }
            set.retainAll(all)
            return set
        }

        private fun standardParameterMap(parameters: SortedMap<String, Any>?): SortedMap<String, Any>? {
            if (parameters == null || parameters.isEmpty()) {
                return parameters
            }
            var hasNullValue = false
            for (o in parameters.values) {
                if (o == null) {
                    hasNullValue = true
                    break
                }
            }
            if (!hasNullValue) {
                return parameters
            }
            val withoutNullValueMap = TreeMap<String, Any>()
            for (e in parameters.entries) {
                val value = e.value
                if (value != null) {
                    withoutNullValueMap[e.key] = value
                }
            }
            return withoutNullValueMap
        }

        @JvmStatic
        fun currentFilter(): Filter<*>? {
            val executingFilters = EXECUTING_FILTERS_LOCAL.get()
            return executingFilters?.peek()
        }

        @JvmStatic
        fun executing(filter: Filter<*>?, block: Runnable) {
            if (filter == null) {
                block.run()
                return
            }
            if (filter is Exported) {
                throw IllegalArgumentException("The filter cannot be exported filter")
            }
            var executingFilters = EXECUTING_FILTERS_LOCAL.get()
            if (executingFilters == null) {
                executingFilters = LinkedList()
                executingFilters.add(filter)
                EXECUTING_FILTERS_LOCAL.set(executingFilters)
                try {
                    block.run()
                } finally {
                    EXECUTING_FILTERS_LOCAL.remove()
                }
            } else {
                if (executingFilters.contains(filter)) {
                    throw IllegalStateException(
                        "A dead recursion was discovered during the filter execution process, " +
                            "where the filter \"" +
                            filter +
                            "\" to be executed is the same as the filters \"" +
                            executingFilters +
                            "\" currently being executed in the context."
                    )
                }
                executingFilters.push(filter)
                try {
                    block.run()
                } finally {
                    executingFilters.pop()
                }
            }
        }

        @JvmStatic
        fun hasUserFilter(filter: Filter<*>?): Boolean {
            if (filter == null) {
                return false
            }
            return filter !is Exported || !(filter as Exported).isLogicalDeletedFilter()
        }
    }
}

private fun affectedSourceIds(filters: List<CacheableFilter<Props>>, e: EntityEvent<*>): Collection<*>? {
    if (filters.size == 1) {
        return filters[0].getAffectedSourceIds(e)
    }
    var ids: MutableSet<Any>? = null
    for (filter in filters) {
        val someIds = filter.getAffectedSourceIds(e)
        if (someIds != null && someIds.isNotEmpty()) {
            if (ids == null) {
                ids = LinkedHashSet()
            }
            for (someId in someIds) {
                if (someId != null) {
                    ids.add(someId)
                }
            }
        }
    }
    return if (ids == null || ids.isEmpty()) null else ids
}

private fun affectedSourceIds(filters: List<CacheableFilter<Props>>, e: AssociationEvent): Collection<*>? {
    if (filters.size == 1) {
        return filters[0].getAffectedSourceIds(e)
    }
    var ids: MutableSet<Any>? = null
    for (filter in filters) {
        val someIds = filter.getAffectedSourceIds(e)
        if (someIds != null && someIds.isNotEmpty()) {
            if (ids == null) {
                ids = LinkedHashSet()
            }
            for (someId in someIds) {
                if (someId != null) {
                    ids.add(someId)
                }
            }
        }
    }
    return if (ids == null || ids.isEmpty()) null else ids
}
