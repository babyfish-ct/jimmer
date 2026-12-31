package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface RecursiveListFieldConfig<E : Any, T : Table<E>> : RecursiveFieldConfig<E, T>, ListFieldConfig<E, T> {

    @OldChain
    override fun filter(filter: FieldFilter<T>?): RecursiveListFieldConfig<E, T>

    @OldChain
    override fun batch(size: Int): RecursiveListFieldConfig<E, T>

    @OldChain
    override fun limit(limit: Int): RecursiveListFieldConfig<E, T> = limit(limit, 0)

    @OldChain
    override fun limit(limit: Int, offset: Int): RecursiveListFieldConfig<E, T>

    @OldChain
    override fun depth(depth: Int): RecursiveListFieldConfig<E, T>

    @OldChain
    override fun recursive(strategy: RecursionStrategy<E>?): RecursiveListFieldConfig<E, T>
}
