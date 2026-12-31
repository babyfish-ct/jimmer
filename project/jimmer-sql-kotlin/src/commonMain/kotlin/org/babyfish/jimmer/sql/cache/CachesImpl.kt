package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.event.Triggers

open class CachesImpl private constructor(
    private val _triggers: Triggers,
    private val _objectCacheMap: Map<ImmutableType, UsedCache<*, *>?>,
    private val _propCacheMap: Map<ImmutableProp, UsedCache<*, *>?>,
    private val _operator: CacheOperator?,
    private val _abandonedCallback: CacheAbandonedCallback?,
    private val _disableAll: Boolean,
    private val _disabledTypes: Set<ImmutableType>,
    private val _disabledProps: Set<ImmutableProp>
) : Caches {

    constructor(
        triggers: Triggers,
        objectCacheMap: Map<ImmutableType, Cache<*, *>?>,
        propCacheMap: Map<ImmutableProp, Cache<*, *>?>,
        operator: CacheOperator?,
        abandonedCallback: CacheAbandonedCallback?
    ) : this(
        triggers,
        buildObjectCacheMap(triggers, objectCacheMap, operator),
        buildPropCacheMap(triggers, propCacheMap, operator),
        operator,
        abandonedCallback,
        false,
        emptySet(),
        emptySet()
    )

    constructor(
        base: CachesImpl,
        cfg: CacheDisableConfig
    ) : this(
        base._triggers,
        base._objectCacheMap,
        base._propCacheMap,
        base._operator,
        base._abandonedCallback,
        cfg.isDisableAll(),
        cfg.getDisabledTypes(),
        cfg.getDisabledProps()
    )

    open val objectCacheMap: Map<ImmutableType, UsedCache<*, *>?>
        get() = _objectCacheMap.toMap()

    open val propCacheMap: Map<ImmutableProp, UsedCache<*, *>?>
        get() = _propCacheMap.toMap()

    @Suppress("UNCHECKED_CAST")
    override fun <K, V> getObjectCache(type: ImmutableType): UsedCache<K, V>? {
        if (_disableAll || _disabledTypes.contains(type)) {
            return null
        }
        return UsedCacheImpl.export(
            _objectCacheMap[type] as UsedCache<K, V>?
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun <K, V> getPropertyCache(prop: ImmutableProp): UsedCache<K, V>? {
        if (!prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"$prop\" is not declared in entity")
        }
        if (_disableAll ||
            _disabledProps.contains(prop) ||
            _disabledTypes.contains(prop.targetType)
        ) {
            return null
        }
        return UsedCacheImpl.export(
            _propCacheMap[prop] as UsedCache<K, V>?
        )
    }

    override val abandonedCallback: CacheAbandonedCallback?
        get() = _abandonedCallback

    override fun isAffectedBy(e: DatabaseEvent): Boolean =
        (e.connection != null) == _triggers.isTransaction

    open fun getOperator(): CacheOperator? = _operator

    companion object {

        fun isEmpty(caches: Caches): Boolean {
            val impl = caches as CachesImpl
            return impl._objectCacheMap.isEmpty() && impl._propCacheMap.isEmpty()
        }

        fun initialize(caches: Caches, sqlClient: SqlClient) {
            val impl = caches as CachesImpl
            val operator = impl._operator
            if (operator != null) {
                operator.initialize(sqlClient)
            }
        }
    }
}

private fun buildObjectCacheMap(
    triggers: Triggers,
    objectCacheMap: Map<ImmutableType, Cache<*, *>?>,
    operator: CacheOperator?
): Map<ImmutableType, UsedCache<*, *>?> {
    val wrapperMap = linkedMapOf<ImmutableType, UsedCache<*, *>?>()
    for ((type, cache) in objectCacheMap) {
        wrapperMap[type] = wrapObjectCache(triggers, cache, operator)
    }
    return wrapperMap
}

private fun buildPropCacheMap(
    triggers: Triggers,
    propCacheMap: Map<ImmutableProp, Cache<*, *>?>,
    operator: CacheOperator?
): Map<ImmutableProp, UsedCache<*, *>?> {
    val wrapperMap = linkedMapOf<ImmutableProp, UsedCache<*, *>?>()
    for ((prop, cache) in propCacheMap) {
        wrapperMap[prop] = wrapPropCache(triggers, cache, operator)
    }
    return wrapperMap
}

@Suppress("UNCHECKED_CAST")
private fun wrapObjectCache(
    triggers: Triggers,
    cache: Cache<*, *>?,
    operator: CacheOperator?
): UsedCache<*, *>? {
    if (cache == null) {
        return null
    }
    val wrapper: UsedCache<Any, Any?> = UsedCacheImpl.wrap(
        cache as Cache<Any, Any?>,
        operator
    )!!
    triggers.addEntityListener(wrapper.type()) { e ->
        if ((e.connection != null) == triggers.isTransaction) {
            val id = e.id
            wrapper.delete(id, e.reason)
        }
    }
    return wrapper
}

@Suppress("UNCHECKED_CAST")
private fun wrapPropCache(
    triggers: Triggers,
    cache: Cache<*, *>?,
    operator: CacheOperator?
): UsedCache<*, *>? {
    if (cache == null) {
        return null
    }
    val prop = cache.prop()
        ?: throw IllegalArgumentException("The argument is not property cache")
    if (!prop.declaringType.isEntity) {
        throw IllegalArgumentException("\"$prop\" is not declared in entity")
    }
    val wrapper: UsedCache<Any, Any?> = UsedCacheImpl.wrap(
        cache as Cache<Any, Any?>,
        operator
    )!!
    if (prop.isAssociation(TargetLevel.PERSISTENT)) {
        triggers.addAssociationListener(prop) { e ->
            if ((e.connection != null) == triggers.isTransaction) {
                val id = e.sourceId
                wrapper.delete(id, e.reason)
            }
        }
    }
    return wrapper
}
