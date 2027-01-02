package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableExProxy
import java.time.temporal.Temporal
import java.util.Date
import java.util.function.Supplier

interface MutableBaseQuery : MutableQuery {

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableBaseQuery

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
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableBaseQuery {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableBaseQuery {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): MutableBaseQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableBaseQuery {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableBaseQuery {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): MutableBaseQuery

    @OldChain
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableBaseQuery {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableBaseQuery

    @OldChain
    override fun orderByIf(condition: Boolean, orders: List<@JvmSuppressWildcards Order>): MutableBaseQuery {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    override fun groupBy(vararg expressions: Expression<*>): MutableBaseQuery

    override fun having(vararg predicates: Predicate?): MutableBaseQuery

    fun <B : BaseTable> select(projection: BaseTableProjection<B>): ConfigurableBaseQuery<B>

    /**
     * Select an entity table as a typed source, with properties accessed directly
     * on the result of `asBaseTable()`. Only columns required by its consumers are propagated.
     */
    fun <T : Table<*>> select(table: T): ConfigurableBaseQuery<T>

    @Suppress("UNCHECKED_CAST")
    fun <T : Table<*>, TEX : TableExProxy<*, T>> select(table: TEX): ConfigurableBaseQuery<T> =
        select(table as T)

    fun <T : Table<*>> addSelect(table: T): ConfigurableBaseQuery.Query1<T>

    @Suppress("UNCHECKED_CAST")
    fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): ConfigurableBaseQuery.Query1<T> =
        addSelect(table as T)

    fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): ConfigurableBaseQuery.Query1<T>

    fun <V> addSelect(expr: Expression<V>): ConfigurableBaseQuery.Query1<Expression<V>>

    fun addSelect(expr: StringExpression): ConfigurableBaseQuery.Query1<StringExpression>

    fun <V> addSelect(expr: NumericExpression<V>): ConfigurableBaseQuery.Query1<NumericExpression<V>>
        where V : Number, V : Comparable<V>

    fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): ConfigurableBaseQuery.Query1<ComparableExpression<V>>

    fun <V : Date> addSelect(expr: DateExpression<V>): ConfigurableBaseQuery.Query1<DateExpression<V>>

    fun <V> addSelect(expr: TemporalExpression<V>): ConfigurableBaseQuery.Query1<TemporalExpression<V>>
        where V : Temporal, V : Comparable<*>
}
