package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface ListLoader<S, T> {

    @NewChain
    fun forConnection(con: SqlConnection?): ListLoader<S, T>

    fun load(source: S): List<T> = loadCommand(source).execute()

    fun load(source: S, limit: Int, offset: Int): List<T> =
        loadCommand(source, limit, offset).execute()

    fun loadCommand(source: S): Executable<List<T>> =
        loadCommand(source, Int.MAX_VALUE, 0)

    fun loadCommand(source: S, limit: Int, offset: Int): Executable<List<T>>

    fun batchLoad(sources: Collection<S>): Map<S, List<T>> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<S>): Executable<Map<S, List<T>>>
}
