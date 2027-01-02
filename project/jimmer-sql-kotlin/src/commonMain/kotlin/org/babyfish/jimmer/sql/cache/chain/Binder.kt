package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

expect interface Binder<K> {

    fun type(): ImmutableType?

    fun prop(): ImmutableProp?

    open fun tracingMode(): TrackingMode

    fun deleteAll(keys: Collection<K>, reason: Any?)

    enum class TrackingMode {
        NONE,
        CONSUMER,
        PRODUCER
    }
}
