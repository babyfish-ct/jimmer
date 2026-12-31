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
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.FieldFilterArgs
import org.babyfish.jimmer.sql.fetcher.spi.FieldFilterArgsImplementor

internal class MiddleEntityJoinFieldFilter(
    private val deeperFilter: FieldFilter<Table<*>>,
    private val deeperPropName: String
) : FieldFilter<Table<*>> {

    override fun apply(args: FieldFilterArgs<Table<*>>) {
        deeperFilter.apply(Args(args, deeperPropName))
    }

    private class Args(
        private val raw: FieldFilterArgs<*>,
        private val deeperPropName: String
    ) : FieldFilterArgsImplementor<Table<*>> {

        override fun getTable(): Table<*> =
            raw.getTable().join<Table<*>>(deeperPropName)

        @OldChain
        override fun where(vararg predicates: Predicate?): Sortable =
            raw.where(*predicates)

        @OldChain
        override fun orderBy(vararg expressions: Expression<*>): Sortable =
            raw.orderBy(*expressions)

        @OldChain
        override fun orderBy(vararg orders: Order): Sortable =
            raw.orderBy(*orders)

        @OldChain
        override fun orderBy(orders: List<Order>): Sortable =
            raw.orderBy(orders)

        override fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
            raw.createSubQuery(table)

        override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
            table: AssociationTable<SE, ST, TE, TT>
        ): MutableSubQuery = raw.createAssociationSubQuery(table)

        override fun <K> getKey(): K = raw.getKey()

        override fun <K> getKeys(): Collection<K> = raw.getKeys()

        override fun query(): AbstractMutableQueryImpl =
            (raw as FieldFilterArgsImplementor<*>).query()
    }
}
