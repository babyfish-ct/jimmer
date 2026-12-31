package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import java.sql.Connection

interface ListLoader<S, T> {

    @NewChain
    fun forConnection(con: Connection?): ListLoader<S, T>

    fun load(source: S): List<T> = loadCommand(source).execute()

    fun load(source: S, limit: Int, offset: Int): List<T> =
        loadCommand(source, limit, offset).execute()

    fun loadCommand(source: S): Executable<List<T>> =
        loadCommand(source, Int.MAX_VALUE, 0)

    fun loadCommand(source: S, limit: Int, offset: Int): Executable<List<T>>

    fun batchLoad(sources: Collection<@JvmSuppressWildcards S>): Map<S, List<T>> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<@JvmSuppressWildcards S>): Executable<Map<S, List<T>>>
}
