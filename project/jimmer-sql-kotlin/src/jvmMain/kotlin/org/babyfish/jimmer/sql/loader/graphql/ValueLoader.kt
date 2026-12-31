package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import java.sql.Connection

interface ValueLoader<S, V> {

    @NewChain
    fun forConnection(con: Connection?): ValueLoader<S, V>

    fun load(source: S): V = loadCommand(source).execute()

    fun loadCommand(source: S): Executable<V>

    fun batchLoad(sources: Collection<@JvmSuppressWildcards S>): Map<S, V> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<@JvmSuppressWildcards S>): Executable<Map<S, V>>
}
