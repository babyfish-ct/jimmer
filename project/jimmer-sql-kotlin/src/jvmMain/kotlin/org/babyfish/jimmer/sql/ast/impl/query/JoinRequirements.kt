package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import java.util.IdentityHashMap

internal class JoinRequirements {

    private var map: MutableMap<TableImplementor<*>, JoinType>? = null

    fun require(table: TableImplementor<*>, joinType: JoinType) {
        var map = this.map
        if (map == null) {
            map = IdentityHashMap()
            this.map = map
        }
        val oldJoinType = map[table]
        if (oldJoinType == null || oldJoinType == joinType) {
            map[table] = joinType
        } else {
            map[table] = JoinType.INNER
        }
    }

    fun get(table: TableImplementor<*>): JoinType? {
        val map = this.map
        return map?.get(table)
    }
}
