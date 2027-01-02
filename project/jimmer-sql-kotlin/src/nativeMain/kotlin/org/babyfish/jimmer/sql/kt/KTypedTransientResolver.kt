package org.babyfish.jimmer.sql.kt

import org.babyfish.jimmer.sql.TypedTransientResolver

interface KTypedTransientResolver<E : Any, ID : Any, V> :
    KTransientResolver<ID, V>, TypedTransientResolver<E, ID, V> {
    override fun resolve(ids: Collection<ID>, context: TypedTransientResolver.Context<E>): Map<ID, V>
}
