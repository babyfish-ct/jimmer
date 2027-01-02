package org.babyfish.jimmer.sql.cache.spi

import org.babyfish.jimmer.sql.cache.PropCacheInvalidator
import org.babyfish.jimmer.sql.di.AopProxyProvider
import org.babyfish.jimmer.sql.filter.impl.FilterWrapper
import java.lang.reflect.Method

open class PropCacheInvalidators() {

    companion object {

        @JvmStatic
        fun isGetAffectedSourceIdsOverridden(
            o: Any?,
            eventType: Class<*>,
            aopProxyProvider: AopProxyProvider?
        ): Boolean {
            if (o is Collection<*>) {
                return isGetAffectedSourceIdsOverridden(o, eventType, aopProxyProvider)
            }
            return isGetAffectedSourceIdsOverridden0(o, eventType, aopProxyProvider)
        }

        @JvmStatic
        fun isGetAffectedSourceIdsOverridden(
            objects: Collection<*>,
            entityType: Class<*>,
            aopProxyProvider: AopProxyProvider?
        ): Boolean {
            for (o in objects) {
                if (isGetAffectedSourceIdsOverridden0(o, entityType, aopProxyProvider)) {
                    return true
                }
            }
            return false
        }

        private fun isGetAffectedSourceIdsOverridden0(
            o: Any?,
            eventType: Class<*>,
            aopProxyProvider: AopProxyProvider?
        ): Boolean {
            var target = FilterWrapper.unwrap(o)
            if (target !is PropCacheInvalidator) {
                return false
            }
            var type: Class<*>? = null
            if (aopProxyProvider != null) {
                type = aopProxyProvider.getTargetClass(target)
            }
            if (type == null) {
                type = target.javaClass
            }
            val method: Method = try {
                type.getMethod("getAffectedSourceIds", eventType)
            } catch (ex: NoSuchMethodException) {
                throw AssertionError(
                    "Internal bug: No `getAffectedSourceIds(${eventType.name})`"
                )
            }
            return method.declaringClass !== PropCacheInvalidator::class.java
        }
    }
}
