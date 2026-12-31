package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.SqlConfigurable
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.sql.ast.query.selectable.ReturningSelectable
import org.babyfish.jimmer.compat.PlatformSupplier

interface MutableUpdate :
    Filterable, Executable<Int>, ReturningSelectable, SqlConfigurable<MutableUpdate> {

    @OldChain
    fun setTypeMatchMode(mode: TypeMatchMode): MutableUpdate

    @OldChain
    fun <X> set(path: PropExpression<X>, value: X): MutableUpdate

    @OldChain
    fun <X> set(path: PropExpression<X>, value: Expression<X>): MutableUpdate

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableUpdate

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
    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    @OldChain
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableUpdate {
        if (condition) {
            where(predicate)
        }
        return this
    }

    /**
     * Avoid using this method whenever possible, using
     * `Dynamic Predicates` are a more convenient approach.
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
     * Therefore, Jimmer provides `Dynamic Predicate`
     *
     * - **Java**: eqIf, neIf, ltIf, leIf, gtIf, geIf, likeIf, ilikeIf, betweenIf
     * - **Kotlin**: eq?, ne?, lt?, le?, gt?, ge?, like?, ilike?, betweenIf?
     *
     * Taking Java's `geIf` as an example, this functionality
     * is ultimately implemented like this.
     * ```
     * where(table.price().geIf(minPrice))
     * ```
     *
     * @param condition The condition
     * @param block     A lambda to create predicate when condition is true
     * @return Return the current object to support chain programming style
     */
    @OldChain
    override fun whereIf(condition: Boolean, block: PlatformSupplier<Predicate>): MutableUpdate {
        if (condition) {
            where(block.get())
        }
        return this
    }
}
