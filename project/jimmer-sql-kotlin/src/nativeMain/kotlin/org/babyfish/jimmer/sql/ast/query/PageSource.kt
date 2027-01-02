package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.runtime.SqlClientImplementor

interface PageSource {

    val pageIndex: Int

    val pageSize: Int

    val orders: List<Order>

    val sqlClient: SqlClientImplementor
}
