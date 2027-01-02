package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.loader.graphql.FilterableListLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection
import java.util.Collections

internal open class ListLoaderImpl<SE, TE, TT : Table<TE>> private constructor(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val prop: ImmutableProp,
    private val filter: FieldFilter<*>?
) : FilterableListLoader<SE, TE, TT> {

    constructor(sqlClient: JSqlClientImplementor, prop: ImmutableProp) :
        this(sqlClient, null, prop, null)

    override fun forConnection(con: Connection?): FilterableListLoader<SE, TE, TT> {
        if (this.con === con) {
            return this
        }
        return ListLoaderImpl<SE, TE, TT>(sqlClient, con, prop, filter)
    }

    override fun forFilter(filter: FieldFilter<TT>?): FilterableListLoader<SE, TE, TT> {
        if (this.filter === filter) {
            return this
        }
        return ListLoaderImpl<SE, TE, TT>(sqlClient, con, prop, filter)
    }

    @Suppress("UNCHECKED_CAST")
    override fun loadCommand(source: SE, limit: Int, offset: Int): Executable<List<TE>> {
        if (source is Collection<*>) {
            throw IllegalArgumentException(
                "source cannot be collection, do you want to call 'batchLoadCommand'?"
            )
        }
        return SingleCommand<List<TE>>(
            sqlClient,
            con,
            prop,
            filter as FieldFilter<Table<ImmutableSpi>>?,
            limit,
            offset,
            source as ImmutableSpi,
            Collections.emptyList<TE>()
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun batchLoadCommand(sources: Collection<SE>): Executable<Map<SE, List<TE>>> =
        BatchCommand<SE, List<TE>>(
            sqlClient,
            con,
            prop,
            filter as FieldFilter<Table<ImmutableSpi>>?,
            sources as Collection<ImmutableSpi>,
            Collections.emptyList<TE>()
        )
}
