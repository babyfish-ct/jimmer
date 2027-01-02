package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.loader.AbstractDataLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

internal open class DataLoader(
    sqlClient: JSqlClientImplementor,
    con: Connection?,
    prop: ImmutableProp,
    filter: FieldFilter<*>?,
    limit: Int,
    offset: Int,
    rawValue: Boolean
) : AbstractDataLoader(
    sqlClient,
    con,
    null,
    null,
    prop,
    if (prop.isAssociation(TargetLevel.ENTITY)) targetFetcher(prop.targetType) else null,
    null,
    filter,
    limit,
    offset,
    rawValue
) {

    constructor(
        sqlClient: JSqlClientImplementor,
        con: Connection?,
        prop: ImmutableProp,
        filter: FieldFilter<*>?
    ) : this(
        sqlClient,
        con,
        prop,
        filter,
        Int.MAX_VALUE,
        0,
        false
    )
}

@Suppress("UNCHECKED_CAST")
private fun targetFetcher(targetType: ImmutableType): Fetcher<*> =
    FetcherImpl<Any>(targetType.javaClass as Class<Any>).allTableFields()
