package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.meta.PropId

interface EntityCollection<E> : Collection<E> {

    fun items(): Iterable<Item<E>>

    interface Item<E> {
        fun getEntity(): E

        fun getOriginalEntities(): Iterable<E>
    }

    companion object {
        @JvmStatic
        fun <E> of(propIds: Array<PropId>): EntityCollection<E> =
            if (propIds.isEmpty()) {
                EntityList<E>()
            } else {
                EntitySet<E>(propIds)
            }
    }
}
