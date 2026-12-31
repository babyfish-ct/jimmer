package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.query.selectable.SubSelectable
import java.util.function.Supplier

interface MutableSubQuery : MutableQuery, SubSelectable {

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableSubQuery

    /**
     * This method is deprecated, using `Dynamic Predicates`
     * is a more convenient approach.
     *
     * Please look at this example:
     * ```
     * whereIf(name != null, table.name().eq(name))
     * ```
     * When `name` is null, this code works because
     * `eq(null)` is automatically translated by Jimmer
     * to `isNull()`, which doesn't cause an exception.
     *
     * Let's look at another example:
     * ```
     * whereIf(minPrice != null, table.price().ge(minPrice))
     * ```
     * Except RUST marco, almost all programming languages
     * calculate all parameters first and then call the function.
     * Therefore, before `whereIf` is executed, `ge(null)`
     * already causes an exception.
     *
     * For this reason, `whereIf` provides an overloaded form with a lambda parameter:
     * ```
     * whereIf(minPrice != null, () -> table.price().ge(minPrice))
     * ```
     * Although this overloaded form can solve this problem,
     * it ultimately adds a mental burden during development.
     *
     * Therefore, Jimmer provides `Dynamic Predicates`
     *
     * - **Java**: eqIf, neIf, ltIf, leIf, gtIf, geIf, likeIf, ilikeIf, betweenIf
     * - **Kotlin**: eq?, ne?, lt?, le?, gt?, ge?, like?, ilike?, betweenIf?
     *
     * Taking Java's `geIf` as an example, this functionality
     * is ultimately implemented like this.
     * ```
     * where(table.price().geIf(minPrice))
     * ```
     */
    @OldChain
    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableSubQuery {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableSubQuery {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): MutableSubQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableSubQuery {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): MutableSubQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableSubQuery {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableSubQuery

    @OldChain
    override fun orderByIf(condition: Boolean, orders: List<@JvmSuppressWildcards Order>): MutableSubQuery {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    @OldChain
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableSubQuery {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    @OldChain
    override fun groupBy(vararg expressions: Expression<*>): MutableSubQuery

    @OldChain
    override fun having(vararg predicates: Predicate?): MutableSubQuery

    fun exists(): Predicate

    fun notExists(): Predicate
}
