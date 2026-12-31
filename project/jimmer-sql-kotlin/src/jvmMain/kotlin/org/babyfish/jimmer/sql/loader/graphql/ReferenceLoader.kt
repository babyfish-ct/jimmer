package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import java.sql.Connection

interface ReferenceLoader<S, T> {

    @NewChain
    fun forConnection(con: Connection?): ReferenceLoader<S, T>

    fun load(source: S): T = loadCommand(source).execute()

    fun loadCommand(source: S): Executable<T>

    fun batchLoad(sources: Collection<@JvmSuppressWildcards S>): Map<S, T> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<@JvmSuppressWildcards S>): Executable<Map<S, T>>
}
