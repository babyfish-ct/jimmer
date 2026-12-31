package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.query.AbstractMutableQueryImpl
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.Sortable
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.fetcher.spi.FieldFilterArgsImplementor
import java.util.Collections
import java.util.Objects
import java.util.function.Supplier

class FieldFilterArgsImpl<T : Table<*>> private constructor(
    private val query: AbstractMutableQueryImpl,
    private val tableValue: T,
    keys: Collection<Any?>
) : FieldFilterArgsImplementor<T> {

    private val keys: Collection<Any?> = Collections.unmodifiableCollection(keys)

    private var sorted: Boolean = false

    override fun getTable(): T = tableValue

    fun isSorted(): Boolean = sorted

    @Suppress("UNCHECKED_CAST")
    override fun <K> getKey(): K {
        if (keys.size > 1) {
            throw IllegalStateException("Too much keys")
        }
        return keys.iterator().next() as K
    }

    @Suppress("UNCHECKED_CAST")
    override fun <K> getKeys(): Collection<K> = keys as Collection<K>

    @OldChain
    override fun where(vararg predicates: Predicate?): Sortable =
        query.where(*predicates)

    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    @OldChain
    override fun whereIf(condition: Boolean, predicate: Predicate?): Sortable =
        query.whereIf(condition, predicate)

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): Sortable =
        query.whereIf(condition, block)

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): Sortable {
        if (!sorted) {
            sorted = expressions.any { Objects.nonNull(it) }
        }
        return query.orderBy(*expressions)
    }

    @OldChain
    override fun orderBy(vararg orders: Order): Sortable {
        if (!sorted) {
            sorted = orders.any { Objects.nonNull(it) }
        }
        return query.orderBy(*orders)
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): Sortable {
        if (!sorted) {
            sorted = orders.any { Objects.nonNull(it) }
        }
        return query.orderBy(orders)
    }

    override fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
        query.createSubQuery(table)

    override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery = query.createAssociationSubQuery(table)

    override fun query(): AbstractMutableQueryImpl = query

    companion object {

        @JvmStatic
        fun <T : Table<*>> of(
            query: AbstractMutableQueryImpl,
            table: T,
            keys: Collection<Any?>?
        ): FieldFilterArgsImpl<T> = FieldFilterArgsImpl(
            query,
            table,
            Objects.requireNonNull(keys, "keys cannot be null")!!
        )
    }
}
