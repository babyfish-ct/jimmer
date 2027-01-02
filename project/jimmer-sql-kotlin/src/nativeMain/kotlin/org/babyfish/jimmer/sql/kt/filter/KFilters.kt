package org.babyfish.jimmer.sql.kt.filter

import kotlin.reflect.KClass
import kotlin.reflect.KProperty1
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.sql.compat.PlatformSortedMap

interface KFilters {
    fun <T : Any> getFilter(type: KClass<T>, shardingOnly: Boolean = false): KFilter<T>?
    fun <T : Any> getTargetFilter(prop: KProperty1<*, T?>, shardingOnly: Boolean = false): KFilter<T>?
    fun getParameterMapRef(type: KClass<*>): Ref<PlatformSortedMap<String, Any>?>?
    fun getTargetParameterMapRef(prop: KProperty1<*, *>): Ref<PlatformSortedMap<String, Any>?>?
}
