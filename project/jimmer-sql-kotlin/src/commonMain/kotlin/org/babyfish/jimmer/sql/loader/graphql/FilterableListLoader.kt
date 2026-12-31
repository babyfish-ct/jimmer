package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.runtime.SqlConnection

interface FilterableListLoader<SE, TE, TT : Table<TE>> : ListLoader<SE, TE> {

    @NewChain
    override fun forConnection(con: SqlConnection?): FilterableListLoader<SE, TE, TT>

    @NewChain
    fun forFilter(filter: FieldFilter<TT>?): FilterableListLoader<SE, TE, TT>
}
