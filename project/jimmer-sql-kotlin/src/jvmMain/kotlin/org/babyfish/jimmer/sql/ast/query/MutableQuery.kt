package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import java.util.function.Supplier

interface MutableQuery : Sortable {

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): MutableQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableQuery {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): MutableQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableQuery {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableQuery

    @OldChain
    override fun orderByIf(condition: Boolean, orders: List<@JvmSuppressWildcards Order>): MutableQuery {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    @OldChain
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableQuery {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    @OldChain
    fun groupBy(vararg expressions: Expression<*>): MutableQuery

    @OldChain
    fun having(vararg predicates: Predicate?): MutableQuery
}
