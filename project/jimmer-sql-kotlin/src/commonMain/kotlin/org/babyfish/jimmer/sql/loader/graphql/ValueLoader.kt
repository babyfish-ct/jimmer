package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface ValueLoader<S, V> {

    @NewChain
    fun forConnection(con: SqlConnection?): ValueLoader<S, V>

    fun load(source: S): V = loadCommand(source).execute()

    fun loadCommand(source: S): Executable<V>

    fun batchLoad(sources: Collection<S>): Map<S, V> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<S>): Executable<Map<S, V>>
}
