package org.babyfish.jimmer.sql.filter.impl

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.Sortable
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.table.spi.UntypedJoinDisabledTableProxy
import org.babyfish.jimmer.sql.filter.FilterArgs
import java.util.ArrayList

@Suppress("UNCHECKED_CAST")
open class FilterArgsImpl<P : Props>(
    private val tableLikeImplementor: TableLikeImplementor<*>,
    props: Props,
    forCache: Boolean
) : FilterArgs<P> {

    private val _props: P = run {
        var p: Props = props
        if (forCache) {
            p = if (p is TableImplementor<*>) {
                UntypedJoinDisabledTableProxy<Any?>(p as TableImplementor<Any?>, JOIN_DISABLED_REASON)
            } else {
                val proxy = p as TableProxy<Any?>
                proxy.__disableJoin<TableProxy<Any?>>(JOIN_DISABLED_REASON)
            }
        }
        p as P
    }

    private val predicates = ArrayList<Predicate>()

    override fun getTable(): P =
        _props

    @OldChain
    override fun where(vararg predicates: Predicate?): Sortable {
        val list = this.predicates
        for (predicate in predicates) {
            if (predicate != null) {
                list.add(predicate)
            }
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg expressions: Expression<*>): Sortable {
        val filterable: FilterableImplementor = tableLikeImplementor.statement
        if (filterable is Sortable) {
            filterable.orderBy(*expressions)
        }
        return this
    }

    @OldChain
    override fun orderBy(vararg orders: Order): Sortable {
        val filterable: FilterableImplementor = tableLikeImplementor.statement
        if (filterable is Sortable) {
            filterable.orderBy(*orders)
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<Order>): Sortable {
        val filterable: FilterableImplementor = tableLikeImplementor.statement
        if (filterable is Sortable) {
            filterable.orderBy(orders)
        }
        return this
    }

    override fun createSubQuery(table: TableProxy<*>): MutableSubQuery {
        val filterable: FilterableImplementor = tableLikeImplementor.statement
        return filterable.createSubQuery(table)
    }

    override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery {
        val filterable: FilterableImplementor = tableLikeImplementor.statement
        return filterable.createAssociationSubQuery(table)
    }

    open fun unwrap(): AbstractMutableStatementImpl =
        tableLikeImplementor.statement

    open fun toPredicates(): List<Predicate> =
        predicates

    companion object {
        private const val JOIN_DISABLED_REASON = "it is not allowed by in filter"
    }
}
