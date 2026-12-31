package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.meta.ImmutableType

actual fun produceImmutable(type: ImmutableType, block: (Any?) -> Unit): Any? =
    Internal.produce(type, null, DraftConsumer<Any> { draft -> block(draft) })
