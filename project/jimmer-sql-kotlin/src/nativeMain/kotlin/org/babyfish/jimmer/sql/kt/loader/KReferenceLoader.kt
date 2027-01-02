package org.babyfish.jimmer.sql.kt.loader

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface KReferenceLoader<S : Any, T : Any> {
    @NewChain
    fun forConnection(con: SqlConnection): KReferenceLoader<S, T>
    @NewChain
    fun forFilter(filter: KFieldFilterDsl<T>.() -> Unit): KReferenceLoader<S, T>
    fun load(source: S, con: SqlConnection? = null): T?
    fun batchLoad(sources: Collection<S>, con: SqlConnection? = null): Map<S, T>
}
