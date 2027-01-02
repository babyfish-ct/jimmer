package org.babyfish.jimmer.sql

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.impl.util.GenericValidator
import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.cache.CachesImpl
import org.babyfish.jimmer.sql.cache.spi.PropCacheInvalidators
import org.babyfish.jimmer.sql.di.AopProxyProvider
import org.babyfish.jimmer.sql.di.TransientResolverProvider
import org.babyfish.jimmer.sql.event.AssociationEvent
import org.babyfish.jimmer.sql.event.EntityEvent
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Type
import java.util.ArrayList

class TransientResolverManager(
    private val transientResolverProvider: TransientResolverProvider,
    private val aopProxyProvider: AopProxyProvider?
) {

    private var sqlClient: JSqlClient? = null

    private val resolverCache: PropCache<TransientResolver<*, *>?> =
        PropCache({ createResolver(it) }, true)

    fun initialize(sqlClient: JSqlClient) {
        if (this.sqlClient != null) {
            throw IllegalStateException("The current object has been initialized")
        }
        this.sqlClient = sqlClient
        val caches: Caches? = sqlClient.caches
        if (caches != null) {
            // Important, initialize necessary resolvers
            for (type in (caches as CachesImpl).objectCacheMap.keys) {
                for (prop in type.props.values) {
                    if (prop.hasTransientResolver()) {
                        get(prop)
                    }
                }
            }
            for (prop in (caches as CachesImpl).propCacheMap.keys) {
                if (prop.hasTransientResolver()) {
                    get(prop)
                }
            }
        }
    }

    fun get(prop: ImmutableProp): TransientResolver<*, *>? =
        resolverCache.get(prop)

    fun getTransientResolverProvider(): TransientResolverProvider =
        transientResolverProvider

    private fun createResolver(prop: ImmutableProp): TransientResolver<*, *>? {
        val resolver = createResolver0(prop)
        if (resolver != null) {
            val cache: Cache<Any?, Any?>? = sqlClient().caches.getPropertyCache<Any?, Any?>(prop)
            if (cache != null &&
                PropCacheInvalidators.isGetAffectedSourceIdsOverridden(
                    resolver,
                    EntityEvent::class.java,
                    aopProxyProvider
                )
            ) {
                sqlClient().triggers.addEntityListener { e ->
                    val ids = resolver.getAffectedSourceIds(e)
                    if (ids != null && ids.isNotEmpty()) {
                        val nonNullIds = ArrayList<Any?>(ids.size)
                        for (id in ids) {
                            if (id != null) {
                                nonNullIds.add(id)
                            }
                        }
                        if (nonNullIds.isNotEmpty()) {
                            cache.deleteAll(nonNullIds)
                        }
                    }
                }
            }
            if (cache != null &&
                PropCacheInvalidators.isGetAffectedSourceIdsOverridden(
                    resolver,
                    AssociationEvent::class.java,
                    aopProxyProvider
                )
            ) {
                sqlClient().triggers.addAssociationListener { e ->
                    val ids = resolver.getAffectedSourceIds(e)
                    if (ids != null && ids.isNotEmpty()) {
                        val nonNullIds = ArrayList<Any?>(ids.size)
                        for (id in ids) {
                            if (id != null) {
                                nonNullIds.add(id)
                            }
                        }
                        if (nonNullIds.isNotEmpty()) {
                            cache.deleteAll(nonNullIds)
                        }
                    }
                }
            }
        }
        return resolver
    }

    @Suppress("UNCHECKED_CAST")
    private fun createResolver0(prop: ImmutableProp): TransientResolver<*, *>? {
        if (!prop.declaringType.isEntity) {
            throw IllegalArgumentException("\"" + prop + "\" is not declared in entity")
        }
        val trans = prop.getAnnotation(Transient::class.java) ?: return null
        var resolverType: Class<*> = trans.value.java
        val resolverRef = trans.ref
        if (resolverType == Void.TYPE && resolverRef.isEmpty()) {
            return null
        }
        var resolver: TransientResolver<*, *>? = null
        if (resolverRef.isNotEmpty()) {
            try {
                resolver = transientResolverProvider.get(resolverRef, sqlClient())
            } catch (ex: Exception) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", the \"" +
                        transientResolverProvider.javaClass.name +
                        ".get(String)\" throws exception",
                    ex
                )
            }
            if (resolver == null) {
                throw ModelException(
                    "Illegal property \"" +
                        this +
                        "\", the \"" +
                        transientResolverProvider.javaClass.name +
                        ".get(String)\" returns null"
                )
            }
            resolverType = resolver.javaClass
        }
        val expectedType: Type = if (prop.isReferenceList(TargetLevel.ENTITY)) {
            Generics.makeParameterizedType(
                List::class.java,
                Generics.makeWildcardType(
                    arrayOf<Type>(Classes.boxTypeOf(prop.targetType!!.idProp!!.returnClass)),
                    null
                )
            )
        } else if (prop.isReference(TargetLevel.ENTITY)) {
            Classes.boxTypeOf(prop.targetType!!.idProp!!.returnClass)
        } else {
            prop.genericType
        }
        GenericValidator(prop, Transient::class.java, resolverType, TransientResolver::class.java)
            .expect(0, prop.declaringType.idProp!!.genericType)
            .expect(1, expectedType, true)
            .validate()
        if (resolver != null) {
            return resolver
        }
        try {
            return transientResolverProvider.get(
                resolverType as Class<TransientResolver<*, *>>,
                sqlClient()
            )
        } catch (ex: Exception) {
            throw convertResolverConstructorError(prop, ex)
        }
    }

    private fun sqlClient(): JSqlClient =
        sqlClient ?: throw IllegalStateException(
            "The transient resolver manager is not ready because the initialization of sqlClient is 'MANUAL' " +
                "but the sqlClient is not initialized"
        )

    companion object {

        private fun convertResolverConstructorError(prop: ImmutableProp, throwable: Throwable): RuntimeException {
            var cause = throwable
            if (cause is InvocationTargetException) {
                cause = cause.targetException
            }
            return ModelException(
                "Cannot create resolver \"" +
                    prop.getAnnotation(Transient::class.java)!!.value +
                    "\" for property \"" +
                    prop +
                    "\"",
                cause
            )
        }
    }
}
