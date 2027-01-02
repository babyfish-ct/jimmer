package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.loader.graphql.FilterableReferenceLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

internal open class ReferenceLoaderImpl<SE, TE, TT : Table<TE>>(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val prop: ImmutableProp,
    private val filter: FieldFilter<*>?
) : FilterableReferenceLoader<SE, TE, TT> {

    constructor(
        sqlClient: JSqlClientImplementor,
        prop: ImmutableProp
    ) : this(sqlClient, null, prop, null)

    override fun forConnection(con: Connection?): FilterableReferenceLoader<SE, TE, TT> {
        if (this.con === con) {
            return this
        }
        return ReferenceLoaderImpl<SE, TE, TT>(sqlClient, con, prop, filter)
    }

    override fun forFilter(filter: FieldFilter<TT>?): FilterableReferenceLoader<SE, TE, TT> {
        if (this.filter === filter) {
            return this
        }
        if (!prop.isNullable && filter != null) {
            throw IllegalArgumentException(
                "Cannot create filterable loader for \"$prop\", " +
                    "non-null association does not accept filter"
            )
        }
        return ReferenceLoaderImpl<SE, TE, TT>(sqlClient, con, prop, filter)
    }

    @Suppress("UNCHECKED_CAST")
    override fun loadCommand(source: SE): Executable<TE> {
        if (source is Collection<*>) {
            throw IllegalArgumentException(
                "source cannot be collection, do you want to call 'batchLoadCommand'?"
            )
        }
        return SingleCommand<TE>(
            sqlClient,
            con,
            prop,
            filter as FieldFilter<Table<ImmutableSpi>>?,
            Int.MAX_VALUE,
            0,
            source as ImmutableSpi,
            null
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun batchLoadCommand(sources: Collection<SE>): Executable<Map<SE, TE>> =
        BatchCommand<SE, TE>(
            sqlClient,
            con,
            prop,
            filter as FieldFilter<Table<ImmutableSpi>>?,
            sources as Collection<ImmutableSpi>,
            null
        )
}
