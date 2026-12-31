package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.table.Table

interface RecursiveReferenceFieldConfig<E : Any, T : Table<E>> : RecursiveFieldConfig<E, T>, ReferenceFieldConfig<E, T> {

    @OldChain
    override fun filter(filter: FieldFilter<T>?): RecursiveReferenceFieldConfig<E, T>

    @OldChain
    override fun batch(size: Int): RecursiveReferenceFieldConfig<E, T>

    @OldChain
    override fun fetchType(fetchType: ReferenceFetchType?): RecursiveReferenceFieldConfig<E, T>

    @OldChain
    override fun depth(depth: Int): RecursiveReferenceFieldConfig<E, T>

    @OldChain
    override fun recursive(strategy: RecursionStrategy<E>?): RecursiveReferenceFieldConfig<E, T>
}
