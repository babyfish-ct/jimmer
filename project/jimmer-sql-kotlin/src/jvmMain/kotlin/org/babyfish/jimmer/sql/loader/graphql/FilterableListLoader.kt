package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import java.sql.Connection

interface FilterableListLoader<SE, TE, TT : Table<TE>> : ListLoader<SE, TE> {

    @NewChain
    override fun forConnection(con: Connection?): FilterableListLoader<SE, TE, TT>

    @NewChain
    fun forFilter(filter: FieldFilter<TT>?): FilterableListLoader<SE, TE, TT>
}
