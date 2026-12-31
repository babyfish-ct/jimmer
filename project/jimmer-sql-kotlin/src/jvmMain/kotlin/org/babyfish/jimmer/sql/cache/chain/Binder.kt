package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface Binder<K> {

    fun type(): ImmutableType?

    fun prop(): ImmutableProp?

    fun tracingMode(): TrackingMode = TrackingMode.NONE

    fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    enum class TrackingMode {
        NONE,
        CONSUMER,
        PRODUCER
    }
}
