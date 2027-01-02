package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.loader.AbstractDataLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

open class DataLoader(
    sqlClient: JSqlClientImplementor,
    con: Connection?,
    path: FetchPath?,
    field: Field
) : AbstractDataLoader(
    sqlClient,
    con,
    field.entityType,
    path,
    field.prop,
    field.getChildFetcher(true),
    field.recursionStrategy,
    field.filter,
    field.limit,
    field.offset,
    field.isRawId
)
