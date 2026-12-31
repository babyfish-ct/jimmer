package org.babyfish.jimmer.sql.event.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.Queries
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.sql.Connection

open class BackRefIds {

    companion object {

        @JvmStatic
        fun findBackRefIds(
            sqlClient: JSqlClientImplementor,
            backProp: ImmutableProp,
            id: Any?,
            con: Connection?
        ): List<*> {
            val backRefType = backProp.declaringType
            val thisType = backProp.targetType
            val prop = backProp.mappedBy
            if (prop != null && prop.isColumnDefinition) {
                return Queries
                    .createQuery(
                        sqlClient,
                        thisType,
                        ExecutionPurpose.EVICT,
                        FilterLevel.IGNORE_USER_FILTERS
                    ) { q, table ->
                        q.where(table.getId<Any?>().eq(id))
                        q.where(table.getAssociatedId<Any?>(prop).isNotNull())
                        q.select(table.getAssociatedId<Any?>(prop))
                    }
                    .execute(con)
            }
            return Queries
                .createQuery(
                    sqlClient,
                    backRefType,
                    ExecutionPurpose.EVICT,
                    FilterLevel.IGNORE_USER_FILTERS
                ) { q, table ->
                    q.where(table.getAssociatedId<Any?>(backProp).eq(id))
                    q.select(table.getId<Any?>())
                }
                .distinct()
                .execute(con)
        }
    }
}
