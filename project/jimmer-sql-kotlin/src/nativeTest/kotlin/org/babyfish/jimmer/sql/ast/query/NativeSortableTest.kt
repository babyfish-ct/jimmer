package org.babyfish.jimmer.sql.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.compat.PlatformSupplier
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate

private class RecordingSortable : Sortable {
    val predicates = mutableListOf<Predicate>()
    val expressions = mutableListOf<Expression<*>>()
    val orders = mutableListOf<Order>()

    override fun where(vararg predicates: Predicate?): Sortable = apply {
        this.predicates += predicates.filterNotNull()
    }

    override fun orderBy(vararg expressions: Expression<*>): Sortable = apply {
        this.expressions += expressions
    }

    override fun orderBy(vararg orders: Order): Sortable = apply {
        this.orders += orders
    }

    override fun orderBy(orders: List<Order>): Sortable = apply {
        this.orders += orders
    }
}

class NativeSortableTest {

    @Test
    fun testFilterableAndSortableDefaults() {
        val sortable = RecordingSortable()
        val predicate = Expression.value(1).eq(1)
        val expression = Expression.value(1)
        val order = expression.asc()

        sortable.where(predicate, null)
        sortable.whereIf(true, predicate)
        sortable.whereIf(false, predicate)
        sortable.whereIf(true, PlatformSupplier { predicate })
        sortable.whereIf(false, PlatformSupplier { error("must not execute") })
        assertEquals(3, sortable.predicates.size)

        sortable.orderBy(expression)
        sortable.orderBy(order)
        sortable.orderBy(listOf(order))
        sortable.orderByIf(true, expression)
        sortable.orderByIf(false, expression)
        sortable.orderByIf(true, order)
        sortable.orderByIf(false, order)
        sortable.orderByIf(true, listOf(order))
        sortable.orderByIf(false, listOf(order))
        sortable.orderByIf(true, PlatformSupplier { listOf(order) })
        sortable.orderByIf(false, PlatformSupplier { error("must not execute") })

        assertEquals(2, sortable.expressions.size)
        assertEquals(5, sortable.orders.size)
    }
}
