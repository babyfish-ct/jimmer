package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder

object MutationRender {

    @JvmStatic
    fun alias(builder: SqlBuilder, table: TableLikeImplementor<*>): String {
        return alias(builder, table.realTable(builder.astContext))
    }

    @JvmStatic
    fun alias(builder: SqlBuilder, table: RealTable): String {
        return builder.alias(table)
    }
}
