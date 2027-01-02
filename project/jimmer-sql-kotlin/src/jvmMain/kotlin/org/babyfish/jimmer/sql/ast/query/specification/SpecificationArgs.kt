package org.babyfish.jimmer.sql.ast.query.specification

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.function.Supplier

open class SpecificationArgs<E, T : TableLike<E>>(
    applier: PredicateApplier
) {

    open val applier: PredicateApplier = applier

    @Suppress("UNCHECKED_CAST")
    private val table0: T = applier.table as T

    open val table: T
        get() = table0

    private val query: AbstractMutableStatementImpl = applier.query

    open fun where(vararg predicates: Predicate?): SpecificationArgs<E, T> {
        applier.where(*predicates)
        return this
    }

    open fun where(condition: Boolean, predicate: Predicate?): SpecificationArgs<E, T> {
        if (condition) {
            applier.where(predicate)
        }
        return this
    }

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
    open fun whereIf(condition: Boolean, predicate: Predicate?): SpecificationArgs<E, T> {
        if (condition) {
            applier.where(predicate)
        }
        return this
    }

    open fun whereIf(condition: Boolean, block: Supplier<Predicate>): SpecificationArgs<E, T> {
        if (condition) {
            applier.where(block.get())
        }
        return this
    }

    open fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
        query.createSubQuery(table)

    open fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery =
        query.createAssociationSubQuery(table)

    open fun <XE, XT : Table<XE>> child(): SpecificationArgs<XE, XT> =
        SpecificationArgs<XE, XT>(applier)
}
