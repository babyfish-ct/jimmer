package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import java.sql.Connection

interface FilterableReferenceLoader<SE, TE, TT : Table<TE>> : ReferenceLoader<SE, TE> {

    @NewChain
    override fun forConnection(con: Connection?): FilterableReferenceLoader<SE, TE, TT>

    @NewChain
    fun forFilter(filter: FieldFilter<TT>?): FilterableReferenceLoader<SE, TE, TT>
}
