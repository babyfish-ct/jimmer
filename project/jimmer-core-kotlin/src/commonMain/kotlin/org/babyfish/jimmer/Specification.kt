package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.compat.PlatformClass

@ApiIgnore
interface Specification<E> {
    fun entityType(): PlatformClass<E>
}

