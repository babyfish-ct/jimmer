package org.babyfish.jimmer.sql.cache.chain

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

actual interface Binder<K> {

    actual fun type(): ImmutableType?

    actual fun prop(): ImmutableProp?

    actual open fun tracingMode(): TrackingMode = TrackingMode.NONE

    actual fun deleteAll(keys: Collection<@JvmSuppressWildcards K>, reason: Any?)

    actual enum class TrackingMode {
        NONE,
        CONSUMER,
        PRODUCER
    }
}
