package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface RecursiveFieldConfig<E : Any, T : Table<E>> : FieldConfig<E, T> {

    @OldChain
    override fun filter(filter: FieldFilter<T>?): RecursiveFieldConfig<E, T>

    @OldChain
    override fun batch(size: Int): RecursiveFieldConfig<E, T>

    @OldChain
    fun depth(depth: Int): RecursiveFieldConfig<E, T>

    @OldChain
    fun recursive(strategy: RecursionStrategy<E>?): RecursiveFieldConfig<E, T>
}
