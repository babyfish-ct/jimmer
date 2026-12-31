package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface ListFieldConfig<E : Any, T : Table<E>> : FieldConfig<E, T> {

    @OldChain
    override fun filter(filter: FieldFilter<T>?): ListFieldConfig<E, T>

    @OldChain
    override fun batch(size: Int): ListFieldConfig<E, T>

    @OldChain
    fun limit(limit: Int): ListFieldConfig<E, T> = limit(limit, 0)

    @OldChain
    fun limit(limit: Int, offset: Int): ListFieldConfig<E, T>
}
