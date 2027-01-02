package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.util.function.Supplier

interface MutableRecursiveBaseQuery<R : TableLike<*>> : MutableBaseQuery {

    fun recursive(): R

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableRecursiveBaseQuery<R>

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
     * it ultimately adds a metal burden during development.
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
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableRecursiveBaseQuery<R> {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableRecursiveBaseQuery<R> {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): MutableRecursiveBaseQuery<R>

    @OldChain
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableRecursiveBaseQuery<R> {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): MutableRecursiveBaseQuery<R>

    @OldChain
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableRecursiveBaseQuery<R> {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableRecursiveBaseQuery<R>

    @OldChain
    override fun orderByIf(condition: Boolean, orders: List<@JvmSuppressWildcards Order>): MutableRecursiveBaseQuery<R> {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    @OldChain
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableRecursiveBaseQuery<R> {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    override fun groupBy(vararg expressions: Expression<*>): MutableRecursiveBaseQuery<R>

    override fun having(vararg predicates: Predicate?): MutableRecursiveBaseQuery<R>
}
