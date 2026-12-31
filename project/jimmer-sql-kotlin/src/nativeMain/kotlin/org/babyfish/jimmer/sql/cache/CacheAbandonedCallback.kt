package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp

actual interface CacheAbandonedCallback {

    actual fun abandoned(prop: ImmutableProp, reason: Reason)

    actual enum class Reason {
        CACHEABLE_FILTER_REQUIRED,
        PARAMETERIZED_CACHE_REQUIRED,
        FIELD_FILTER_USED
    }

    actual companion object {
        private val NO_OP: CacheAbandonedCallback = object : CacheAbandonedCallback {
            override fun abandoned(prop: ImmutableProp, reason: Reason) {
            }
        }

        actual fun log(): CacheAbandonedCallback = NO_OP
    }
}
