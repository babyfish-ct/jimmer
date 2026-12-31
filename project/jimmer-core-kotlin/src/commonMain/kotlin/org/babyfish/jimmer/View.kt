package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore

/**
 * Interface for generated DTO class of entity type
 */
@ApiIgnore
interface View<E> : Dto<E> {

    fun toEntity(): E

    override fun toImmutable(): E = toEntity()
}
