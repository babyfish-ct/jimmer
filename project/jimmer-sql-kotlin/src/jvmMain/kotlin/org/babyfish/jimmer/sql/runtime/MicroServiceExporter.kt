package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.Entities
import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.EntitiesImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.util.Objects

open class MicroServiceExporter(sqlClient: JSqlClient) {

    private val sqlClient: JSqlClientImplementor =
        Objects.requireNonNull(sqlClient, "sqlClient cannot be null") as JSqlClientImplementor

    @Suppress("UNCHECKED_CAST")
    fun findByIds(
        ids: Collection<*>,
        fetcher: Fetcher<*>,
    ): List<ImmutableSpi> {
        val fetchedType: ImmutableType = fetcher.immutableType
        val client: JSqlClient =
            if (sqlClient.filters.getFilter(fetchedType) == null) {
                sqlClient
            } else {
                sqlClient.caches { cfg -> cfg.disable(fetchedType) }
            }
        val entities: Entities = (client.entities as EntitiesImpl).forExporter()
        return entities.findByIds(fetcher as Fetcher<ImmutableSpi>, ids)
    }

    @Suppress("UNCHECKED_CAST")
    fun findByAssociatedIds(
        prop: ImmutableProp,
        targetIds: Collection<*>,
        fetcher: Fetcher<*>,
    ): List<Tuple2<Any?, ImmutableSpi>> {
        val fetchedType: ImmutableType = fetcher.immutableType
        if (prop.declaringType !== fetchedType) {
            throw IllegalArgumentException(
                "The root entity type of fetcher is \"" +
                    fetchedType +
                    "\" is not declaring type of \"" +
                    prop +
                    "\""
            )
        }
        val query = MutableRootQueryImpl<Table<ImmutableSpi>>(
            sqlClient,
            prop.declaringType,
            ExecutionPurpose.EXPORT,
            FilterLevel.DEFAULT
        )
        val targetIdExpr: Expression<Any?> = query
            .getTable<Table<*>>()
            .join<Table<*>>(prop.name)
            .get<Any?>(prop.targetType!!.idProp.name)
        return query
            .where(targetIdExpr.`in`(targetIds))
            .select(
                targetIdExpr,
                (query.getTable<Table<ImmutableSpi>>()).fetch(
                    fetcher as Fetcher<ImmutableSpi>
                )
            )
            .execute()
    }
}
