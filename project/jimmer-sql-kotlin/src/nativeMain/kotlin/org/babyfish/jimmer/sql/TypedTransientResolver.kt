package org.babyfish.jimmer.sql

import org.babyfish.jimmer.meta.ImmutableProp

interface TypedTransientResolver<E, ID, V> : TransientResolver<ID, V> {
    fun resolve(ids: Collection<ID>, context: Context<E>): Map<ID, V>

    interface Context<E> {
        val content: Collection<out E>
        val prop: ImmutableProp
    }
}
