package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableRowCountDestructive
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.query.MutableQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.ArrayList
import java.util.Collections
import java.util.function.Supplier

abstract class AbstractMutableQueryImpl : AbstractMutableStatementImpl, MutableQuery {

    private val groupByExpressions: MutableList<Expression<*>> = ArrayList()

    private var havingPredicatesField: MutableList<Predicate> = ArrayList()

    private val orderList: MutableList<Order> = ArrayList()

    private var orderByPriority: Int = ORDER_BY_PRIORITY_STATEMENT

    private var acceptedByPriority: Int = ORDER_BY_PRIORITY_STATEMENT

    protected constructor(sqlClient: JSqlClientImplementor) : super(sqlClient)

    protected constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType
    ) : super(sqlClient, immutableType)

    protected constructor(
        sqlClient: JSqlClientImplementor,
        table: TableLike<*>
    ) : super(sqlClient, table)

    open fun bindParent(parent: AbstractMutableStatementImpl) {
    }

    override fun where(vararg predicates: Predicate?): AbstractMutableQueryImpl {
        return super.where(*predicates) as AbstractMutableQueryImpl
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
    override fun whereIf(condition: Boolean, predicate: Predicate?): AbstractMutableQueryImpl {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): AbstractMutableQueryImpl {
        if (condition) {
            where(block.get())
        }
        return this
    }

    override fun groupBy(vararg expressions: Expression<*>): AbstractMutableQueryImpl {
        validateMutable()
        for (expression in expressions) {
            groupByExpressions.add(expression)
        }
        return this
    }

    override fun having(vararg predicates: Predicate?): AbstractMutableQueryImpl {
        validateMutable()
        for (predicate in predicates) {
            if (predicate != null) {
                havingPredicatesField.add(predicate)
            }
        }
        return this
    }

    override fun orderBy(vararg expressions: Expression<*>): AbstractMutableQueryImpl {
        validateMutable()
        val orders = Array(expressions.size) {
            Order(expressions[it], OrderMode.ASC, NullOrderMode.UNSPECIFIED)
        }
        return orderBy(*orders)
    }

    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): AbstractMutableQueryImpl {
        if (condition) {
            orderBy(*expressions)
        }
        return this
    }

    override fun orderBy(vararg orders: Order): AbstractMutableQueryImpl {
        validateMutable()
        for (order in orders) {
            addOrder(order)
        }
        return this
    }

    override fun orderByIf(condition: Boolean, vararg orders: Order): AbstractMutableQueryImpl {
        if (condition) {
            orderBy(*orders)
        }
        return this
    }

    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): AbstractMutableQueryImpl {
        if (condition) {
            orderBy(block.get())
        }
        return this
    }

    @OldChain
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): AbstractMutableQueryImpl {
        validateMutable()
        for (order in orders) {
            addOrder(order)
        }
        return this
    }

    @OldChain
    override fun orderByIf(
        condition: Boolean,
        orders: List<@JvmSuppressWildcards Order>
    ): AbstractMutableQueryImpl {
        if (condition) {
            orderBy(orders)
        }
        return this
    }

    fun getHavingPredicate(astContext: AstContext): Predicate? {
        freeze(astContext)
        val ps = havingPredicatesField
        return if (ps.isEmpty()) null else ps[0]
    }

    override fun onFrozen(astContext: AstContext) {
        havingPredicatesField = ArrayList(AbstractMutableStatementImpl.mergePredicates(havingPredicatesField))
        super.onFrozen(astContext)
    }

    open fun accept(
        visitor: AstVisitor,
        overriddenSelections: List<Selection<*>>?,
        withoutSortingAndPaging: Boolean
    ) {
        visitor.visitStatement(this)

        val tableLikeImplementor = tableLikeImplementor
        if (tableLikeImplementor != null) {
            tableLikeImplementor.accept(visitor)
        }

        val havingPredicates = havingPredicatesField
        if (groupByExpressions.isEmpty() && havingPredicates.isNotEmpty()) {
            throw IllegalStateException(
                "Having clause cannot be used without group clause"
            )
        }

        val havingPredicate = getHavingPredicate(visitor.astContext)
        for (predicate in unfrozenPredicates()) {
            (predicate as Ast).accept(visitor)
        }
        for (expression in groupByExpressions) {
            (expression as Ast).accept(visitor)
        }
        if (havingPredicate != null) {
            (havingPredicate as Ast).accept(visitor)
        }
        val astContext = visitor.astContext
        if (withoutSortingAndPaging) {
            val ignoredVisitor = UseJoinOfIgnoredClauseVisitor(astContext)
            for (order in orderList) {
                (order.expression as Ast).accept(ignoredVisitor)
            }
        } else {
            for (order in orderList) {
                (order.expression as Ast).accept(visitor)
            }
        }
        if (overriddenSelections != null) {
            val ignoredVisitor = UseJoinOfIgnoredClauseVisitor(astContext)
            for (selection in overriddenSelections) {
                Ast.from(selection, astContext).accept(ignoredVisitor)
            }
        }
    }

    fun renderTo(builder: SqlBuilder, withoutSortingAndPaging: Boolean, reverseOrder: Boolean) {
        val tableLikeImplementor = tableLikeImplementor
        if (tableLikeImplementor == null) {
            val constantTableName = sqlClient.dialect.getConstantTableName()
            if (constantTableName != null) {
                builder.from().sql(constantTableName)
            }
            renderClausesAfterTable(builder, withoutSortingAndPaging, reverseOrder)
            return
        }
        if (tableLikeImplementor.hasBaseTable()) {
            val tmpBuilder = builder.createTempBuilder()
            renderClausesAfterTable(tmpBuilder, withoutSortingAndPaging, reverseOrder)
            tableLikeImplementor.renderTo(builder)
            builder.appendTempBuilder(tmpBuilder)
        } else {
            tableLikeImplementor.renderTo(builder)
            renderClausesAfterTable(builder, withoutSortingAndPaging, reverseOrder)
        }
    }

    private fun renderClausesAfterTable(
        builder: SqlBuilder,
        withoutSortingAndPaging: Boolean,
        reverseOrder: Boolean
    ) {
        val predicate = getPredicate(builder.astContext)
        val havingPredicate = getHavingPredicate(builder.astContext)
        if (predicate != null) {
            builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
            (predicate as Ast).renderTo(builder)
            builder.leave()
        }
        if (groupByExpressions.isNotEmpty()) {
            builder.enter(AbstractSqlBuilder.ScopeType.GROUP_BY)
            for (expression in groupByExpressions) {
                builder.separator()
                (expression as Ast).renderTo(builder)
            }
            builder.leave()
        }
        if (havingPredicate != null) {
            builder.enter(AbstractSqlBuilder.ScopeType.HAVING)
            (havingPredicate as Ast).renderTo(builder)
            builder.leave()
        }
        if (!withoutSortingAndPaging && orderList.isNotEmpty()) {
            if (reverseOrder) {
                builder.sql(" /* reverse sorting optimization */")
            }
            builder.enter(AbstractSqlBuilder.ScopeType.ORDER_BY)
            for (order in orderList) {
                builder.separator()
                (order.expression as Ast).renderTo(builder)
                if (order.orderMode == OrderMode.DESC) {
                    builder.sql(if (reverseOrder) " asc" else " desc")
                } else {
                    builder.sql(if (reverseOrder) " desc" else " asc")
                }
                when (order.nullOrderMode) {
                    NullOrderMode.NULLS_FIRST ->
                        builder.sql(if (reverseOrder) " nulls last" else " nulls first")
                    NullOrderMode.NULLS_LAST ->
                        builder.sql(if (reverseOrder) " nulls first" else " nulls last")
                    else -> {}
                }
            }
            builder.leave()
        }
    }

    fun isGroupByClauseUsed(): Boolean = groupByExpressions.isNotEmpty()

    override val groupExpressions: List<Expression<*>>
        get() = Collections.unmodifiableList(groupByExpressions)

    override var havingPredicates: List<Predicate>
        get() = Collections.unmodifiableList(havingPredicatesField)
        set(value) {
            havingPredicatesField = ArrayList(value)
        }

    public override val orders: List<Order>
        get() = Collections.unmodifiableList(orderList)

    val acceptedOrderByPriority: Int
        get() = acceptedByPriority

    fun setOrderByPriority(priority: Int) {
        orderByPriority = priority
    }

    private fun addOrder(order: Order?) {
        val priorityDiff = orderByPriority - acceptedByPriority
        if (order == null || priorityDiff < 0) {
            return
        }
        if (priorityDiff > 0) {
            orderList.clear()
            acceptedByPriority = orderByPriority
        }
        orderList.add(order)
        modify()
    }

    private class UseJoinOfIgnoredClauseVisitor(ctx: AstContext) : AstVisitor(ctx) {

        override fun visitSubQuery(subQuery: TypedSubQuery<*>): Boolean = false

        override fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
            val implementor = table.tableLikeImplementor
            if (implementor is TableImplementor<*>) {
                handle(
                    table,
                    prop != null && prop.isId &&
                        (rawId || TableUtils.isRawIdAllowed(implementor, astContext.sqlClient))
                )
            }
        }

        private fun handle(table: RealTable, isRawId: Boolean) {
            val implementor = table.tableLikeImplementor
            if (implementor is TableImplementor<*>) {
                if (implementor.destructive != TableRowCountDestructive.NONE) {
                    if (isRawId) {
                        astContext.useTableId(table)
                        use(table.parent)
                    } else {
                        use(table)
                    }
                }
            }
        }

        private fun use(table: RealTable?) {
            if (table != null) {
                astContext.useTable(table)
                use(table.parent)
            }
        }
    }

    companion object {

        const val ORDER_BY_PRIORITY_STATEMENT = 0

        const val ORDER_BY_PRIORITY_GLOBAL_FILTER = 1

        const val ORDER_BY_PRIORITY_PROP_FILTER = 2
    }
}
