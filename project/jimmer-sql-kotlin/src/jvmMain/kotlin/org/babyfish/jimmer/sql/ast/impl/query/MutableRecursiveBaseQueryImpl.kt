package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.MutableRecursiveBaseQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.function.Function
import java.util.function.Supplier

open class MutableRecursiveBaseQueryImpl<R : TableLike<*>> :
    MutableBaseQueryImpl, MutableRecursiveBaseQuery<R> {

    private val recursive: R

    constructor(
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>,
        recursive: R
    ) : super(sqlClient, table) {
        this.recursive = recursive
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        type: ImmutableType,
        recursiveCreator: Function<TableImplementor<*>, R>
    ) : super(sqlClient, type) {
        this.recursive = recursiveCreator.apply(getTableLikeImplementor() as TableImplementor<*>)
    }

    override fun recursive(): R = recursive

    @Suppress("UNCHECKED_CAST")
    override fun where(vararg predicates: Predicate?): MutableRecursiveBaseQueryImpl<R> {
        return super.where(*predicates) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.whereIf(condition, block) as MutableRecursiveBaseQueryImpl<R>
    }

    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    @Suppress("UNCHECKED_CAST")
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.whereIf(condition, predicate) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg expressions: Expression<*>): MutableRecursiveBaseQueryImpl<R> {
        return super.orderBy(*expressions) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableRecursiveBaseQueryImpl<R> {
        return super.orderBy(orders) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg orders: Order): MutableRecursiveBaseQueryImpl<R> {
        return super.orderBy(*orders) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.orderByIf(condition, *expressions) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(
        condition: Boolean,
        orders: List<@JvmSuppressWildcards Order>
    ): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.orderByIf(condition, orders) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(
        condition: Boolean,
        block: Supplier<List<Order>>
    ): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.orderByIf(condition, block) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableRecursiveBaseQueryImpl<R> {
        return super<MutableBaseQueryImpl>.orderByIf(condition, *orders) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun groupBy(vararg expressions: Expression<*>): MutableRecursiveBaseQueryImpl<R> {
        return super.groupBy(*expressions) as MutableRecursiveBaseQueryImpl<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun having(vararg predicates: Predicate?): MutableRecursiveBaseQueryImpl<R> {
        return super.having(*predicates) as MutableRecursiveBaseQueryImpl<R>
    }

    override fun accept(
        visitor: AstVisitor,
        overriddenSelections: List<Selection<*>>?,
        withoutSortingAndPaging: Boolean
    ) {
        super.accept(visitor, overriddenSelections, withoutSortingAndPaging)
        val astContext = visitor.astContext
        val implementor = astContext.resolveBaseTable(
            BaseTableProxies.resolve(recursive) as BaseTableSymbol
        ) as BaseTableImplementor
        visitor.visitTableReference(
            implementor.realTable(visitor.astContext.joinTypeMergeScope),
            null,
            false
        )
    }
}
