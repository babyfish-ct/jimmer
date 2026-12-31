package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutablePropOfKProperty
import org.babyfish.jimmer.meta.immutableTypeByKClass
import org.babyfish.jimmer.sql.cache.Cache
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.event.DatabaseEvent
import org.babyfish.jimmer.sql.kt.KCaches
import kotlin.reflect.KClass
import kotlin.reflect.KProperty1

internal class KCachesImpl(
    private val javaCaches: Caches
): KCaches {

    override fun <K, V : Any> getObjectCache(type: KClass<V>): Cache<K, V>? =
        javaCaches.getObjectCache(immutableTypeByKClass(type))

    override fun <K, V> getObjectCache(type: ImmutableType): Cache<K, V>? =
        javaCaches.getObjectCache(type)

    override fun <K, V> getPropertyCache(prop: KProperty1<*, *>): Cache<K, V>? =
        javaCaches.getPropertyCache(immutablePropOfKProperty(prop))

    override fun <K, V> getPropertyCache(prop: ImmutableProp): Cache<K, V>? =
        javaCaches.getPropertyCache(prop)

    override fun isAffectedBy(e: DatabaseEvent): Boolean =
        javaCaches.isAffectedBy(e)
}