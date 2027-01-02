package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface FieldConfig<E : Any, T : Table<E>> {

    @OldChain
    fun filter(filter: FieldFilter<T>?): FieldConfig<E, T>

    @OldChain
    fun batch(size: Int): FieldConfig<E, T>
}
