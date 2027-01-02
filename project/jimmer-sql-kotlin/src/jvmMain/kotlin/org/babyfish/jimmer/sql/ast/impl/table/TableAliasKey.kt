package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import java.util.ArrayList
import java.util.Collections

class TableAliasKey private constructor(
    private val statement: AbstractMutableStatementImpl,
    private val path: List<RealTable.Key>
) {

    private val cachedHashCode: Int =
        31 * System.identityHashCode(statement) + path.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is TableAliasKey) {
            return false
        }
        return statement === other.statement && path == other.path
    }

    override fun hashCode(): Int = cachedHashCode

    companion object {

        @JvmStatic
        fun create(table: RealTable): TableAliasKey {
            val path = ArrayList<RealTable.Key>()
            var t: RealTable? = table
            while (t != null) {
                path.add(t.key)
                t = t.parent
            }
            Collections.reverse(path)
            return TableAliasKey(
                table.tableLikeImplementor.statement,
                path
            )
        }
    }
}
