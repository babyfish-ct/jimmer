package org.babyfish.jimmer.sql.kt.fetcher.impl

import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.ast.expr.ColumnExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilter
import org.babyfish.jimmer.sql.kt.fetcher.KFieldFilterDsl
import org.babyfish.jimmer.sql.kt.impl.NativeNonNullTable
import org.babyfish.jimmer.sql.kt.impl.NativeOrder
import org.babyfish.jimmer.sql.kt.impl.NativeQueryScope
import org.babyfish.jimmer.sql.kt.impl.NativeRuntime
import org.babyfish.jimmer.sql.kt.impl.NativeSubQueries
import org.babyfish.jimmer.sql.kt.impl.NativeTableCore
import org.babyfish.jimmer.sql.kt.impl.NativeWildSubQueries
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.FieldFilterArgs

internal class NativeFieldFilterImpl<E : Any>(
    private val block: KFieldFilterDsl<E>.() -> Unit
) : FieldFilter<Table<E>> {
    override fun apply(args: FieldFilterArgs<Table<E>>) {
        throw UnsupportedOperationException("Native field filter must be applied by NativeFetcherListLoader")
    }

    fun applyTo(dsl: KFieldFilterDsl<E>) {
        dsl.block()
    }
}

internal class NativeObjectFieldFilterImpl<E : Any>(
    private val objectFilter: KFieldFilter<E>
) : FieldFilter<Table<E>> {
    override fun apply(args: FieldFilterArgs<Table<E>>) {
        throw UnsupportedOperationException("Native field filter must be applied by NativeFetcherListLoader")
    }

    fun applyTo(dsl: KFieldFilterDsl<E>) {
        with(objectFilter) {
            dsl.applyTo()
        }
    }
}

internal class NativeFieldFilterDslImpl<E : Any>(
    private val runtime: NativeRuntime,
    private val scope: NativeQueryScope,
    root: NativeTableCore
) : KFieldFilterDsl<E> {

    override val table: KNonNullTable<E> = NativeNonNullTable<E>(root)

    private val root: NativeTableCore = root
    internal val predicates = mutableListOf<PredicateNode>()
    internal val orders = mutableListOf<NativeOrder>()

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (predicate in predicates) {
            if (predicate != null) {
                val node = predicate.nativeNode as? PredicateNode
                    ?: error("Invalid predicate in field filter")
                org.babyfish.jimmer.sql.kt.impl.materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override fun orderBy(vararg expressions: KExpression<*>?) {
        for (expression in expressions) {
            if (expression != null) {
                org.babyfish.jimmer.sql.kt.impl.materializeExpressionJoins(expression.nativeNode)
                orders.add(NativeOrder(expression.nativeNode, descending = false, nullsFirst = null))
            }
        }
    }

    override fun orderBy(vararg orders: Order?) {
        for (order in orders) {
            if (order != null) addLegacyOrder(order)
        }
    }

    override fun orderBy(orders: List<Order?>) {
        for (order in orders) {
            if (order != null) addLegacyOrder(order)
        }
    }

    private fun addLegacyOrder(order: Order) {
        val expression = order.expression ?: return
        var node: ExpressionNode<*> = expression.expressionNode()
        if (node is ColumnExpression<*>) {
            val prop = root.resolveProp(node.sql)
            node = org.babyfish.jimmer.sql.kt.impl.NativeColumnNode<Any>(
                root,
                prop,
                root.propColumn(prop)
            )
        }
        org.babyfish.jimmer.sql.kt.impl.materializeExpressionJoins(node)
        orders.add(
            NativeOrder(
                node,
                order.orderMode == OrderMode.DESC,
                when (order.nullOrderMode) {
                    NullOrderMode.NULLS_FIRST -> true
                    NullOrderMode.NULLS_LAST -> false
                    else -> null
                }
            )
        )
    }

    override val subQueries: KSubQueries<KNonNullTable<E>>
        get() = NativeSubQueries(runtime, table)

    override val wildSubQueries: KWildSubQueries<KNonNullTable<E>>
        get() = NativeWildSubQueries(runtime, table)
}
