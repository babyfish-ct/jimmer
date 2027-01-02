package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

interface PageSource {

    val pageIndex: Int

    val pageSize: Int

    val orders: List<Order>

    val sqlClient: JSqlClientImplementor

    companion object {

        @JvmStatic
        fun of(pageIndex: Int, pageSize: Int, query: AbstractMutableQueryImpl): PageSource {
            val index = pageIndex
            val size = pageSize
            return object : PageSource {
                override val pageIndex: Int
                    get() = index

                override val pageSize: Int
                    get() = size

                override val orders: List<Order>
                    get() = query.orders

                override val sqlClient: JSqlClientImplementor
                    get() = query.sqlClient
            }
        }
    }
}
