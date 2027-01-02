package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.*
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*

internal data class NativeSubQuerySpec(
    val runtime: NativeRuntime,
    val root: NativeTableCore,
    val scope: NativeQueryScope,
    val predicates: List<PredicateNode>,
    val groupBys: List<ExpressionNode<*>>,
    val having: List<PredicateNode>,
    val orders: List<NativeOrder>,
    val distinct: Boolean,
    val limit: Int?,
    val offset: Long?,
    val hint: String?
)

internal class ParenthesizedExpressionNode<T>(
    val inner: ExpressionNode<T>
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("(")
        inner.render(context)
        context.append(")")
    }
}

internal fun <T> ExpressionNode<T>.asScalarOperand(): ExpressionNode<T> =
    if (this is NativeSubQueryNode || this is NativeCompoundSubQueryNode) {
        ParenthesizedExpressionNode(this)
    } else {
        this
    }

@Suppress("UNCHECKED_CAST")
internal fun scalarExpressionNode(node: ExpressionNode<*>): ExpressionNode<*> =
    if (node is NativeSubQueryNode || node is NativeCompoundSubQueryNode) {
        ParenthesizedExpressionNode(node as ExpressionNode<Any?>)
    } else {
        node
    }

internal class NativeSubQueryNode(
    private val selections: List<ExpressionNode<*>>,
    private val spec: NativeSubQuerySpec
) : ExpressionNode<Any?> {
    override fun render(context: SqlRenderContext) {
        renderBody(context, exists = false)
    }

    fun renderExists(context: SqlRenderContext) {
        renderBody(context, exists = true)
    }

    private fun renderBody(context: SqlRenderContext, exists: Boolean) {
        context.append("select ")
        spec.hint?.let { hint ->
            val normalized = if (hint.startsWith("/*")) hint else "/*+ $hint */"
            context.append(normalized).append(" ")
        }
        if (!exists && spec.distinct) context.append("distinct ")
        if (exists) {
            context.append("1")
        } else {
            selections.forEachIndexed { i, node ->
                if (i != 0) context.append(", ")
                node.render(context)
            }
        }
        context.append(" from ").append(nativeTableName(spec.root.immutableType)).append(" ").append(spec.root.alias)
        for (join in spec.scope.joins) appendSqlJoin(context, join)
        appendSqlPredicates(context, spec.predicates)
        if (spec.groupBys.isNotEmpty()) {
            context.append(" group by ")
            spec.groupBys.forEachIndexed { i, n ->
                if (i != 0) context.append(", ")
                n.render(context)
            }
        }
        if (spec.having.isNotEmpty()) {
            context.append(" having ")
            spec.having.forEachIndexed { i, p ->
                if (i != 0) context.append(" and ")
                p.render(context)
            }
        }
        if (spec.orders.isNotEmpty()) {
            context.append(" order by ")
            spec.orders.forEachIndexed { i, o ->
                if (i != 0) context.append(", ")
                scalarExpressionNode(o.expression).render(context)
                context.append(if (o.descending) " desc" else " asc")
            }
        }
        spec.limit?.let {
            context.append(" limit ")
            context.bind(it.toLong(), DbType.LONG)
        }
        spec.offset?.let {
            context.append(" offset ")
            context.bind(it, DbType.LONG)
        }
    }
}

internal class NativeCompoundSubQueryNode(
    private val left: ExpressionNode<*>,
    private val right: ExpressionNode<*>,
    private val operator: String
) : ExpressionNode<Any?> {
    override fun render(context: SqlRenderContext) {
        context.append("(")
        left.render(context)
        context.append(") ").append(operator).append(" (")
        right.render(context)
        context.append(")")
    }
}

internal class NativeSubQueryNonNull<T : Any>(
    private val spec: NativeSubQuerySpec,
    node: ExpressionNode<T>
) : NativeNonNullKExpression<T>(node), KConfigurableSubQuery.NonNull<T> {
    constructor(spec: NativeSubQuerySpec, selections: List<ExpressionNode<*>>) :
        this(spec, NativeSubQueryNode(selections, spec) as ExpressionNode<T>)

    private fun withSpec(newSpec: NativeSubQuerySpec): NativeSubQueryNonNull<T> =
        NativeSubQueryNonNull(newSpec, node)
    private fun withNode(newNode: ExpressionNode<T>): NativeSubQueryNonNull<T> =
        NativeSubQueryNonNull(spec, newNode)

    override fun limit(limit: Int): KConfigurableSubQuery.NonNull<T> = withSpec(spec.copy(limit = limit))
    override fun offset(offset: Long): KConfigurableSubQuery.NonNull<T> = withSpec(spec.copy(offset = offset))
    override fun limit(limit: Int, offset: Long): KConfigurableSubQuery.NonNull<T> = withSpec(spec.copy(limit = limit, offset = offset))
    override fun distinct(): KConfigurableSubQuery.NonNull<T> = withSpec(spec.copy(distinct = true))
    override fun hint(hint: String?): KConfigurableSubQuery.NonNull<T> = withSpec(spec.copy(hint = hint))

    override fun union(other: KTypedSubQuery.NonNull<T>): KTypedSubQuery.NonNull<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "union") as ExpressionNode<T>)
    override fun union(other: KTypedSubQuery.Nullable<T>): KTypedSubQuery.Nullable<T> =
        NativeSubQueryNullable(spec, NativeCompoundSubQueryNode(node, otherNode(other), "union") as ExpressionNode<T>)
    override fun union(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> = unionNonNull(other)
    override fun unionAll(other: KTypedSubQuery.NonNull<T>): KTypedSubQuery.NonNull<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "union all") as ExpressionNode<T>)
    override fun unionAll(other: KTypedSubQuery.Nullable<T>): KTypedSubQuery.Nullable<T> =
        NativeSubQueryNullable(spec, NativeCompoundSubQueryNode(node, otherNode(other), "union all") as ExpressionNode<T>)
    override fun unionAll(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> = unionAllNonNull(other)
    override fun minus(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "minus") as ExpressionNode<T>)
    override fun intersect(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "intersect") as ExpressionNode<T>)

    private fun otherNode(other: KTypedSubQuery<T>): ExpressionNode<*> =
        (other as? KNonNullExpression<T>)?.nativeNode
            ?: throw IllegalArgumentException("Unsupported native sub-query implementation: $other")
    private fun unionNonNull(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> =
        (other as? KTypedSubQuery.NonNull<T>)?.let { union(it) } ?: throw IllegalArgumentException("Unsupported native sub-query")
    private fun unionAllNonNull(other: KTypedSubQuery<T>): KTypedSubQuery.NonNull<T> =
        (other as? KTypedSubQuery.NonNull<T>)?.let { unionAll(it) } ?: throw IllegalArgumentException("Unsupported native sub-query")
}

internal class NativeSubQueryNullable<T : Any>(
    private val spec: NativeSubQuerySpec,
    node: ExpressionNode<T>
) : NativeNullableKExpression<T>(node), KConfigurableSubQuery.Nullable<T> {
    constructor(spec: NativeSubQuerySpec, selections: List<ExpressionNode<*>>) :
        this(spec, NativeSubQueryNode(selections, spec) as ExpressionNode<T>)

    private fun withSpec(newSpec: NativeSubQuerySpec): NativeSubQueryNullable<T> =
        NativeSubQueryNullable(newSpec, node)
    private fun withNode(newNode: ExpressionNode<T>): NativeSubQueryNullable<T> =
        NativeSubQueryNullable(spec, newNode)

    private fun otherNode(other: KTypedSubQuery<T>): ExpressionNode<*> =
        when (other) {
            is NativeSubQueryNullable<*> -> other.node
            is NativeSubQueryNonNull<*> -> other.node
            is KExpression<*> -> other.nativeNode
            else -> throw IllegalArgumentException("Unsupported native sub-query implementation: $other")
        }

    override fun limit(limit: Int): KConfigurableSubQuery.Nullable<T> = withSpec(spec.copy(limit = limit))
    override fun offset(offset: Long): KConfigurableSubQuery.Nullable<T> = withSpec(spec.copy(offset = offset))
    override fun limit(limit: Int, offset: Long): KConfigurableSubQuery.Nullable<T> = withSpec(spec.copy(limit = limit, offset = offset))
    override fun distinct(): KConfigurableSubQuery.Nullable<T> = withSpec(spec.copy(distinct = true))
    override fun hint(hint: String?): KConfigurableSubQuery.Nullable<T> = withSpec(spec.copy(hint = hint))

    override fun union(other: KTypedSubQuery<T>): KTypedSubQuery.Nullable<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "union") as ExpressionNode<T>)
    override fun unionAll(other: KTypedSubQuery<T>): KTypedSubQuery.Nullable<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "union all") as ExpressionNode<T>)
    override fun minus(other: KTypedSubQuery<T>): KTypedSubQuery.Nullable<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "minus") as ExpressionNode<T>)
    override fun intersect(other: KTypedSubQuery<T>): KTypedSubQuery.Nullable<T> =
        withNode(NativeCompoundSubQueryNode(node, otherNode(other), "intersect") as ExpressionNode<T>)
}

internal class NativeMutableSubQueryImpl<PP : KPropsLike, E : Any>(
    val runtime: NativeRuntime,
    override val parentTable: PP,
    entityType: ImmutableType,
    val rootCore: NativeTableCore
) : KMutableSubQuery<PP, KNonNullTableEx<E>> {
    private val scope: NativeQueryScope = rootCore.scope ?: NativeQueryScope(runtime, rootCore).also { rootCore.scope = it }
    override val table: KNonNullTableEx<E> = NativeNonNullTable<E>(rootCore)
    private val predicates = mutableListOf<PredicateNode>()
    private val groupBys = mutableListOf<ExpressionNode<*>>()
    private val having = mutableListOf<PredicateNode>()
    private val orders = mutableListOf<NativeOrder>()
    private var distinct = false
    private var limit: Int? = null
    private var offset: Long? = null
    private var hint: String? = null

    private fun spec(): NativeSubQuerySpec {
        val logicalProp = rootCore.immutableType.logicalDeletedProp
        val effectivePredicates = if (logicalProp == null) {
            predicates.toList()
        } else {
            predicates.toList() + nativeLogicalDeletedPredicate(rootCore, logicalProp)
        }
        return NativeSubQuerySpec(
            runtime, rootCore, scope, effectivePredicates, groupBys.toList(),
            having.toList(), orders.toList(), distinct, limit, offset, hint
        )
    }

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? PredicateNode ?: error("Invalid predicate")
                materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) = where(block())

    override fun orderBy(vararg expressions: KExpression<*>?) {
        for (e in expressions) {
            if (e != null) {
                materializeExpressionJoins(e.nativeNode)
                orders.add(NativeOrder(scalarExpressionNode(e.nativeNode), false, null))
            }
        }
    }

    override fun orderBy(vararg orders: Order?) {
        for (o in orders) if (o != null) addLegacyOrder(o)
    }

    override fun orderBy(orders: List<Order?>) {
        for (o in orders) if (o != null) addLegacyOrder(o)
    }

    private fun addLegacyOrder(order: Order) {
        val expr = order.expression ?: return
        orders.add(NativeOrder(
            expr.expressionNode(),
            order.orderMode == org.babyfish.jimmer.sql.ast.query.OrderMode.DESC,
            when (order.nullOrderMode) {
                org.babyfish.jimmer.meta.NullOrderMode.NULLS_FIRST -> true
                org.babyfish.jimmer.meta.NullOrderMode.NULLS_LAST -> false
                else -> null
            }
        ))
    }

    override fun groupBy(vararg expressions: KExpression<*>) {
        for (expression in expressions) {
            materializeExpressionJoins(expression.nativeNode)
            groupBys.add(expression.nativeNode)
        }
    }

    override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? PredicateNode ?: error("Invalid having predicate")
                materializeExpressionJoins(node)
                having.add(node)
            }
        }
    }

    override val subQueries: KSubQueries<KNonNullTableEx<E>>
        get() = NativeSubQueries(runtime, table)
    override val wildSubQueries: KWildSubQueries<KNonNullTableEx<E>>
        get() = NativeWildSubQueries(runtime, table)

    private fun nodeOf(selection: Selection<*>): ExpressionNode<*> = when (selection) {
        is KExpression<*> -> selection.nativeNode.also { materializeExpressionJoins(it) }
        is NativeNonNullTable<*> -> {
            selection.core.materializeReferenceJoin()
            selection.core.idExpression(false).nativeNode
        }
        is NativeNullableTable<*> -> {
            selection.core.materializeReferenceJoin()
            selection.core.idExpression(true).nativeNode
        }
        else -> throw IllegalArgumentException("Unsupported sub-query selection: $selection")
    }

    private fun <T : Any> nonNull(vararg nodes: ExpressionNode<*>): KConfigurableSubQuery.NonNull<T> =
        NativeSubQueryNonNull(spec(), nodes.toList())

    private fun <T : Any> nullable(vararg nodes: ExpressionNode<*>): KConfigurableSubQuery.Nullable<T> =
        NativeSubQueryNullable(spec(), nodes.toList())

    override fun <T : Any> select(expression: KNonNullExpression<T>): KConfigurableSubQuery.NonNull<T> =
        nonNull(expression.nativeNode)

    override fun <T : Any> select(expression: KNullableExpression<T>): KConfigurableSubQuery.Nullable<T> =
        nullable(expression.nativeNode)

    override fun <T : Any> select(table: KNonNullTable<T>): KConfigurableSubQuery.NonNull<T> =
        nonNull(nodeOf(table))

    override fun <T : Any> select(table: KNullableTable<T>): KConfigurableSubQuery.Nullable<T> =
        nullable(nodeOf(table))

    override fun <T1, T2> select(selection1: Selection<T1>, selection2: Selection<T2>): KConfigurableSubQuery.NonNull<Tuple2<T1, T2>> =
        nonNull(nodeOf(selection1), nodeOf(selection2))

    override fun <T1, T2, T3> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>): KConfigurableSubQuery.NonNull<Tuple3<T1, T2, T3>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3))

    override fun <T1, T2, T3, T4> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>): KConfigurableSubQuery.NonNull<Tuple4<T1, T2, T3, T4>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4))

    override fun <T1, T2, T3, T4, T5> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>): KConfigurableSubQuery.NonNull<Tuple5<T1, T2, T3, T4, T5>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4), nodeOf(selection5))

    override fun <T1, T2, T3, T4, T5, T6> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>): KConfigurableSubQuery.NonNull<Tuple6<T1, T2, T3, T4, T5, T6>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4), nodeOf(selection5), nodeOf(selection6))

    override fun <T1, T2, T3, T4, T5, T6, T7> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>): KConfigurableSubQuery.NonNull<Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4), nodeOf(selection5), nodeOf(selection6), nodeOf(selection7))

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>, selection8: Selection<T8>): KConfigurableSubQuery.NonNull<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4), nodeOf(selection5), nodeOf(selection6), nodeOf(selection7), nodeOf(selection8))

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> select(selection1: Selection<T1>, selection2: Selection<T2>, selection3: Selection<T3>, selection4: Selection<T4>, selection5: Selection<T5>, selection6: Selection<T6>, selection7: Selection<T7>, selection8: Selection<T8>, selection9: Selection<T9>): KConfigurableSubQuery.NonNull<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        nonNull(nodeOf(selection1), nodeOf(selection2), nodeOf(selection3), nodeOf(selection4), nodeOf(selection5), nodeOf(selection6), nodeOf(selection7), nodeOf(selection8), nodeOf(selection9))
}
