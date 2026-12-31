package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.EntityBaseTableFactory
import org.babyfish.jimmer.sql.ast.impl.mutation.MutationQuerySupport
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.query.BaseTableProjection
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableBaseQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.time.temporal.Temporal
import java.util.Collections
import java.util.Date
import java.util.function.Supplier

open class MutableBaseQueryImpl : AbstractMutableQueryImpl, MutableBaseQuery {

    private var _parent: AbstractMutableStatementImpl? = null

    private var ctx: StatementContext? = null

    constructor(sqlClient: JSqlClientImplementor) : super(sqlClient)

    constructor(
        sqlClient: JSqlClientImplementor,
        table: TableLike<*>
    ) : super(sqlClient, table)

    constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType
    ) : super(sqlClient, immutableType)

    override val parent: AbstractMutableStatementImpl?
        get() = _parent

    override val context: StatementContext?
        get() = ctx

    override fun where(vararg predicates: Predicate?): MutableBaseQueryImpl {
        return super.where(*predicates) as MutableBaseQueryImpl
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
    @OldChain
    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableBaseQueryImpl {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableBaseQueryImpl {
        if (condition) {
            where(block.get())
        }
        return this
    }

    override fun groupBy(vararg expressions: Expression<*>): MutableBaseQueryImpl {
        return super.groupBy(*expressions) as MutableBaseQueryImpl
    }

    override fun having(vararg predicates: Predicate?): MutableBaseQueryImpl {
        return super.having(*predicates) as MutableBaseQueryImpl
    }

    override fun orderBy(vararg expressions: Expression<*>): MutableBaseQueryImpl {
        return super.orderBy(*expressions) as MutableBaseQueryImpl
    }

    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableBaseQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *expressions) as MutableBaseQueryImpl
    }

    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableBaseQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, block) as MutableBaseQueryImpl
    }

    override fun orderBy(vararg orders: Order): MutableBaseQueryImpl {
        return super.orderBy(*orders) as MutableBaseQueryImpl
    }

    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableBaseQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *orders) as MutableBaseQueryImpl
    }

    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableBaseQueryImpl {
        return super.orderBy(orders) as MutableBaseQueryImpl
    }

    override fun orderByIf(
        condition: Boolean,
        orders: List<@JvmSuppressWildcards Order>
    ): MutableBaseQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, orders) as MutableBaseQueryImpl
    }

    override fun bindParent(parent: AbstractMutableStatementImpl) {
        if (this._parent == null) {
            this._parent = parent
            ctx = parent.context
        } else if (parent is MutableBaseQueryImpl) {
            if (ctx !== parent.context) {
                throw IllegalStateException(
                    "The recursive base query cannot be added to statement context"
                )
            }
        } else if (!MutationQuerySupport.isCompatibleParent(this._parent!!, parent)) {
            throw IllegalStateException(
                "The base query cannot be added to parent query because it is belong to another parent query"
            )
        }
    }

    override fun resolveVirtualPredicate(ctx: AstContext) {
        bindParent(ctx.statement!!)
        super.resolveVirtualPredicate(ctx)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <B : BaseTable> select(projection: BaseTableProjection<B>): ConfigurableBaseQuery<B> {
        return select(
            projection.selections,
            projection.baseTableFactory
        ) as ConfigurableBaseQuery<B>
    }

    override fun <T : Table<*>> select(table: T): ConfigurableBaseQuery<T> {
        return ConfigurableBaseQueryImpl<T>(
            Collections.singletonList(table),
            null,
            this,
            EntityBaseTableFactory.INSTANCE
        )
    }

    fun select(
        selections: List<Selection<*>>,
        baseTableFactory: BaseTableFactory<*, *>?
    ): ConfigurableBaseQuery<BaseTable> {
        return ConfigurableBaseQueryImpl<BaseTable>(
            selections,
            null,
            this,
            baseTableFactory
        )
    }

    override fun <T : Table<*>> addSelect(table: T): ConfigurableBaseQuery.Query1<T> {
        return ConfigurableBaseQueryImpl.Query1Impl<T>(table, this)
    }

    override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): ConfigurableBaseQuery.Query1<T> {
        return ConfigurableBaseQueryImpl.Query1Impl<T>(expr, this)
    }

    override fun <V> addSelect(expr: Expression<V>): ConfigurableBaseQuery.Query1<Expression<V>> {
        return ConfigurableBaseQueryImpl.Query1Impl<Expression<V>>(expr, this)
    }

    override fun addSelect(expr: StringExpression): ConfigurableBaseQuery.Query1<StringExpression> {
        return ConfigurableBaseQueryImpl.Query1Impl<StringExpression>(expr, this)
    }

    override fun <V> addSelect(expr: NumericExpression<V>): ConfigurableBaseQuery.Query1<NumericExpression<V>>
        where V : Number, V : Comparable<V> =
        ConfigurableBaseQueryImpl.Query1Impl<NumericExpression<V>>(expr, this)

    override fun <V : Comparable<*>> addSelect(
        expr: ComparableExpression<V>
    ): ConfigurableBaseQuery.Query1<ComparableExpression<V>> =
        ConfigurableBaseQueryImpl.Query1Impl<ComparableExpression<V>>(expr, this)

    override fun <V : Date> addSelect(expr: DateExpression<V>): ConfigurableBaseQuery.Query1<DateExpression<V>> =
        ConfigurableBaseQueryImpl.Query1Impl<DateExpression<V>>(expr, this)

    override fun <V> addSelect(
        expr: TemporalExpression<V>
    ): ConfigurableBaseQuery.Query1<TemporalExpression<V>>
        where V : Temporal, V : Comparable<*> =
        ConfigurableBaseQueryImpl.Query1Impl<TemporalExpression<V>>(expr, this)

    override fun toString(): String {
        return "MutableBaseQueryImpl{queryType = " + getTable<TableLike<*>>() + "}"
    }
}
