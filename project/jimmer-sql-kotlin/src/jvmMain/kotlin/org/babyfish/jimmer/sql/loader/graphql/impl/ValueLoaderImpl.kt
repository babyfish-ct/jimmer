package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.loader.graphql.ValueLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

internal open class ValueLoaderImpl<S, V>(
    private val sqlClient: JSqlClientImplementor,
    private val con: Connection?,
    private val prop: ImmutableProp
) : ValueLoader<S, V> {

    constructor(
        sqlClient: JSqlClientImplementor,
        prop: ImmutableProp
    ) : this(sqlClient, null, prop)

    override fun forConnection(con: Connection?): ValueLoader<S, V> {
        if (this.con === con) {
            return this
        }
        return ValueLoaderImpl<S, V>(sqlClient, con, prop)
    }

    @Suppress("UNCHECKED_CAST")
    override fun loadCommand(source: S): Executable<V> {
        if (source is Collection<*>) {
            throw IllegalArgumentException(
                "source cannot be collection, do you want to call 'batchLoadCommand'?"
            )
        }
        return SingleCommand<V>(
            sqlClient,
            con,
            prop,
            null,
            Int.MAX_VALUE,
            0,
            source as ImmutableSpi,
            null
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun batchLoadCommand(sources: Collection<S>): Executable<Map<S, V>> =
        BatchCommand<S, V>(
            sqlClient,
            con,
            prop,
            null,
            sources as Collection<ImmutableSpi>,
            null
        )
}
