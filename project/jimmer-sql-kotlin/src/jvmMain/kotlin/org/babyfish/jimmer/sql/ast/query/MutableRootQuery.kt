package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.Specification
import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.JdbcConfigurable
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.query.selectable.RootSelectable
import org.babyfish.jimmer.sql.ast.query.specification.JSpecification
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.sql.Connection
import java.util.function.Supplier

interface MutableRootQuery<T : TableLike<*>> :
    MutableQuery, RootSelectable<T>, JdbcConfigurable<MutableRootQuery<T>> {

    @OldChain
    fun typeMatchMode(mode: TypeMatchMode): MutableRootQuery<T>

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableRootQuery<T>

    @OldChain
    fun where(specification: Specification<*>): MutableRootQuery<T>

    @OldChain
    fun where(specification: JSpecification<*, *>): MutableRootQuery<T>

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
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableRootQuery<T> {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableRootQuery<T> {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): MutableRootQuery<T>

    @OldChain
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableRootQuery<T> {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): MutableRootQuery<T>

    @OldChain
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableRootQuery<T> {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableRootQuery<T>

    @OldChain
    override fun orderByIf(condition: Boolean, orders: List<@JvmSuppressWildcards Order>): MutableRootQuery<T> {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    @OldChain
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableRootQuery<T> {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    override fun groupBy(vararg expressions: Expression<*>): MutableRootQuery<T>

    override fun having(vararg predicates: Predicate?): MutableRootQuery<T>

    fun exists(): Boolean = exists(null)

    fun exists(con: Connection?): Boolean
}
