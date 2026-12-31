package org.babyfish.jimmer.sql.kt.loader

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface KListLoader<S : Any, T : Any> {
    @NewChain
    fun forConnection(con: SqlConnection): KListLoader<S, T>
    @NewChain
    fun forFilter(filter: KFieldFilterDsl<T>.() -> Unit): KListLoader<S, T>
    fun load(source: S, con: SqlConnection? = null): List<T>
    fun batchLoad(sources: Collection<S>, con: SqlConnection? = null): Map<S, List<T>>
}
