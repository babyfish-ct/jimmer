package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.Collections

internal open class SingleCommand<T>(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val prop: ImmutableProp,
    private val filter: FieldFilter<Table<ImmutableSpi>>?,
    private val limit: Int,
    private val offset: Int,
    private val source: ImmutableSpi,
    private val defaultValue: T?
) : Executable<T> {

    override fun execute(con: Connection?): T =
        sqlClient.connectionManager.execute(con ?: this.con) { executeImpl(it) }

    @Suppress("UNCHECKED_CAST")
    private fun executeImpl(con: Connection): T {
        val result = DataLoader(
            sqlClient,
            con,
            prop,
            filter,
            limit,
            offset,
            false
        ).load(Collections.singleton(source))[source] as T?
        return result ?: defaultValue as T
    }
}
