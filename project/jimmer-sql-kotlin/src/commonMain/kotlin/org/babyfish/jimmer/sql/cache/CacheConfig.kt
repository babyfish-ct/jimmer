package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.meta.immutablePropIsRemote
import org.babyfish.jimmer.meta.immutablePropIsTransient
import org.babyfish.jimmer.meta.immutablePropHasTransientResolver
import org.babyfish.jimmer.meta.immutablePropIsReferenceList
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.meta.isReference
import org.babyfish.jimmer.meta.immutablePropSqlTemplate
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.meta.JoinTemplate
import org.babyfish.jimmer.sql.compat.PlatformFunction
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf

open class CacheConfig {

    private var cacheFactoryProvider: PlatformFunction<JsonCodec, CacheFactory>? = null

    private val objectCacheMap = linkedMapOf<ImmutableType, Cache<*, *>?>()

    private val propCacheMap = linkedMapOf<ImmutableProp, Cache<*, *>?>()

    private var _operator: CacheOperator? = null

    private val abandonedCallbacks = linkedSetOf<CacheAbandonedCallback?>()

    @OldChain
    open fun setCacheFactory(cacheFactory: CacheFactory?): CacheConfig {
        this.cacheFactoryProvider = cacheFactory?.let { cf ->
            PlatformFunction<JsonCodec, CacheFactory> { cf }
        }
        return this
    }

    /**
     * Create the cache factory for each SQL client, using that client's resolved JSON codec.
     */
    @OldChain
    open fun setCacheFactoryProvider(
        provider: PlatformFunction<JsonCodec, CacheFactory>?
    ): CacheConfig {
        this.cacheFactoryProvider = provider
        return this
    }

    @OldChain
    open fun <T> setObjectCache(
        type: PlatformClass<T>,
        cache: Cache<*, T>?
    ): CacheConfig {
        if (cache is Cache.Parameterized<*, *>) {
            throw IllegalArgumentException(
                "Object cache cannot be parameterized cache"
            )
        }
        val immutableType = org.babyfish.jimmer.sql.compat.immutableTypeOf(type)
        objectCacheMap[immutableType] = cache
        return this
    }

    @OldChain
    open fun <ST : Table<*>> setAssociatedIdCache(
        prop: TypedProp.Reference<*, *>,
        cache: Cache<*, *>?
    ): CacheConfig =
        setAssociatedIdCache(prop.unwrap(), cache)

    @OldChain
    open fun setAssociatedIdCache(
        prop: ImmutableProp,
        cache: Cache<*, *>?
    ): CacheConfig {
        validateAssociationProp(prop, false)
        propCacheMap[prop] = cache
        return this
    }

    @OldChain
    open fun <T : Any, ST : Table<*>, TT : Table<T>> setAssociatedIdListCache(
        prop: TypedProp.ReferenceList<*, *>,
        cache: Cache<*, List<*>>?
    ): CacheConfig =
        setAssociatedIdListCache(prop.unwrap(), cache)

    @OldChain
    open fun setAssociatedIdListCache(
        prop: ImmutableProp,
        cache: Cache<*, List<*>>?
    ): CacheConfig {
        validateAssociationProp(prop, true)
        propCacheMap[prop] = cache
        return this
    }

    @OldChain
    open fun setCalculatedCache(
        prop: TypedProp<*, *>,
        cache: Cache<*, *>?
    ): CacheConfig =
        setCalculatedCache(prop.unwrap(), cache)

    @OldChain
    open fun setCalculatedCache(
        prop: ImmutableProp,
        cache: Cache<*, *>?
    ): CacheConfig {
        if (!immutablePropHasTransientResolver(prop)) {
            throw IllegalArgumentException("The prop \"$prop\" is transient")
        }
        if (!prop.declaringType.isEntity) {
            throw IllegalArgumentException("The prop \"$prop\" is not declared in entity")
        }
        propCacheMap[prop] = cache
        return this
    }

    @OldChain
    open fun setCacheOperator(operator: CacheOperator?): CacheConfig {
        this._operator = operator
        return this
    }

    @OldChain
    open fun addAbandonedCallback(callback: CacheAbandonedCallback?): CacheConfig {
        abandonedCallbacks.add(callback)
        return this
    }

    @OldChain
    open fun addAbandonedCallbacks(
        callbacks: Collection<CacheAbandonedCallback?>
    ): CacheConfig {
        abandonedCallbacks.addAll(callbacks)
        return this
    }

    private fun validateAssociationProp(prop: ImmutableProp, collection: Boolean) {
        if (immutablePropIsTransient(prop)) {
            throw IllegalArgumentException("The prop \"$prop\" is transient")
        }
        if (immutablePropSqlTemplate(prop) is JoinTemplate) {
            throw IllegalArgumentException(
                "The prop \"" +
                    prop +
                    "\" is decorated by \"@" +
                    JoinTemplate::class.qualifiedName ?: "JoinTemplate" +
                    "\" which does not support cache"
            )
        }
        if (collection && !immutablePropIsReferenceList(prop, TargetLevel.ENTITY)) {
            throw IllegalArgumentException("The prop \"$prop\" is not entity list")
        }
        if (!collection && !prop.isReference(TargetLevel.ENTITY)) {
            throw IllegalArgumentException("The prop \"$prop\" is not entity reference")
        }
        if (!prop.declaringType.isEntity) {
            throw IllegalArgumentException("The prop \"$prop\" is not declared in entity")
        }
        if (immutablePropIsRemote(prop) && prop.mappedBy != null) {
            throw IllegalArgumentException(
                "The prop \"" +
                    prop +
                    "\" cannot is remote reversed(with `mappedBy`) association"
            )
        }
    }

    open fun build(
        microServiceName: String?,
        getAllTypes: (String?) -> Collection<ImmutableType>,
        triggers: Triggers,
        getAffectedTypes: (Collection<ImmutableType>) -> Collection<ImmutableType>,
        jsonCodec: JsonCodec
    ): Caches {
        val cacheFactory = cacheFactoryProvider?.apply(jsonCodec)
        val objectCacheMap = this.objectCacheMap
        val propCacheMap = this.propCacheMap

        val finalObjectCacheMap = linkedMapOf<ImmutableType, Cache<*, *>>()
        val finalPropCacheMap = linkedMapOf<ImmutableProp, Cache<*, *>>()

        if (cacheFactory is FilterStateAware) {
            val affectedTypes =
                getAffectedTypes(getAllTypes(microServiceName))
            cacheFactory.setFilterState { type -> affectedTypes.contains(type) }
        }

        for (type in getAllTypes(microServiceName)) {
            if (type.isEntity) {
                var finalObjectCache = objectCacheMap[type]
                if (finalObjectCache == null && cacheFactory != null) {
                    finalObjectCache = cacheFactory.createObjectCache(type)
                    if (finalObjectCache != null) {
                        if (finalObjectCache is Cache.Parameterized<*, *>) {
                            throw IllegalStateException(
                                "CacheFactory returns illegal cache for \"" +
                                    type +
                                    "\", object cache cannot be parameterized"
                            )
                        }
                    }
                }
                if (finalObjectCache != null) {
                    finalObjectCacheMap[type] = finalObjectCache
                }
                for (prop in type.props.values) {
                    var finalPropCache = propCacheMap[prop]
                    if (finalPropCache == null &&
                        cacheFactory != null &&
                        (!immutablePropIsRemote(prop) || prop.mappedBy == null) &&
                        immutablePropSqlTemplate(prop) == null &&
                        (prop.isAssociation(TargetLevel.ENTITY) || immutablePropHasTransientResolver(prop))
                    ) {
                        finalPropCache =
                            if (immutablePropHasTransientResolver(prop)) {
                                cacheFactory.createResolverCache(prop)
                            } else if (immutablePropIsReferenceList(prop, TargetLevel.ENTITY)) {
                                cacheFactory.createAssociatedIdListCache(prop)
                            } else {
                                cacheFactory.createAssociatedIdCache(prop)
                            }
                    }
                    if (finalPropCache != null) {
                        finalPropCacheMap[prop] = finalPropCache
                    }
                }
            }
        }
        for (prop in finalPropCacheMap.keys) {
            if (prop.isAssociation(TargetLevel.PERSISTENT) &&
                !finalObjectCacheMap.containsKey(prop.targetType)
            ) {
                throw IllegalStateException(
                    "The cache for association property \"" +
                        prop +
                        "\" is configured but there is no cache for the target type \"" +
                        prop.targetType +
                        "\""
                )
            }
        }
        return CachesImpl(
            triggers,
            finalObjectCacheMap,
            finalPropCacheMap,
            _operator,
            CompositeCacheAbandonedCallback.combine(abandonedCallbacks)
        )
    }

}
