package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore

@ApiIgnore
interface Specification<E> {
    fun entityType(): Class<E>
}
