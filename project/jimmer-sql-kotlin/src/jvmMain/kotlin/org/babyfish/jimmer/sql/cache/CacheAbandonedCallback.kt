package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp

interface CacheAbandonedCallback {

    fun abandoned(prop: ImmutableProp, reason: Reason)

    enum class Reason {

        /**
         * Associated objects are filtered by some filters,
         * but some filters are not cacheable filter.
         */
        CACHEABLE_FILTER_REQUIRED,

        /**
         * The method `getParameters()` of
         * cacheable filter or `getParameterMap()` of transient resolver
         * returns a map which is not empty,
         * but the cache is not parameterized.
         */
        PARAMETERIZED_CACHE_REQUIRED,

        /**
         * The field level filter of object fetcher is used
         */
        FIELD_FILTER_USED
    }

    companion object {

        @JvmStatic
        fun log(): CacheAbandonedCallback = CacheAbandonedCallbackForLog.INSTANCE
    }
}
