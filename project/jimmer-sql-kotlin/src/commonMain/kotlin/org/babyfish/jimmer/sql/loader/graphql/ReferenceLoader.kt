package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface ReferenceLoader<S, T> {

    @NewChain
    fun forConnection(con: SqlConnection?): ReferenceLoader<S, T>

    fun load(source: S): T = loadCommand(source).execute()

    fun loadCommand(source: S): Executable<T>

    fun batchLoad(sources: Collection<S>): Map<S, T> =
        batchLoadCommand(sources).execute()

    fun batchLoadCommand(sources: Collection<S>): Executable<Map<S, T>>
}
