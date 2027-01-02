package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface ReferenceFieldConfig<E : Any, T : Table<E>> : FieldConfig<E, T> {

    @OldChain
    override fun batch(size: Int): ReferenceFieldConfig<E, T>

    @OldChain
    override fun filter(filter: FieldFilter<T>?): ReferenceFieldConfig<E, T>

    @OldChain
    fun fetchType(fetchType: ReferenceFetchType?): ReferenceFieldConfig<E, T>
}
