package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.compat.PlatformSupplier

interface MutableDelete : Filterable, Executable<Int> {

    @OldChain
    override fun where(vararg predicates: Predicate?): MutableDelete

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
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableDelete {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: PlatformSupplier<Predicate>): MutableDelete {
        if (condition) {
            where(block.get())
        }
        return this
    }

    fun disableDissociation(): MutableDelete

    fun setMode(mode: DeleteMode): MutableDelete

    fun setTypeMatchMode(mode: TypeMatchMode): MutableDelete
}
