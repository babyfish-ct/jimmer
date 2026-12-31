package org.babyfish.jimmer.sql.kt.loader

import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.lang.NewChain

interface KValueLoader<S: Any, V> {

    @NewChain
    fun forConnection(con: SqlConnection): KValueLoader<S, V>

    fun load(source: S): V

    fun batchLoad(sources: Collection<S>): Map<S, V>
}
