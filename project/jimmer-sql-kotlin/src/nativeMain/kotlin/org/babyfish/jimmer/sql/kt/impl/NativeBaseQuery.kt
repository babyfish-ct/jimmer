package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.JoinKind
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullablePropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutablePropCategory
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNullableKExpression
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.kt.ast.table.KBaseTableSymbol
import kotlin.reflect.KProperty1

internal data class NativeBaseColumn(
    val slot: Int,
    val index: Int,
    val prop: ImmutableProp?,
    val table: NativeTableCore?,
    val selection: Selection<*>,
    val dbType: DbType?,
    val nullable: Boolean
)

internal class NativeAliasedExpressionNode(
    private val expression: ExpressionNode<*>,
    private val alias: String
) : ExpressionNode<Any?> {
    override fun render(context: org.babyfish.jimmer.sql.db.SqlRenderContext) {
        expression.render(context)
        context.append(" ").append(alias)
    }
}

internal class NativeBaseColumnRefNode(
    private val qualifier: String,
    private val index: Int,
    val dbType: DbType?
) : ExpressionNode<Any?> {
    override fun render(context: org.babyfish.jimmer.sql.db.SqlRenderContext) {
        context.append(qualifier).append(".c").append(index.toString())
    }
}

internal class NativeCteSpec(
    val name: String,
    val columnCount: Int,
    val initial: NativeBaseQuerySource,
    val recursive: NativeBaseQuerySource,
    val joinCondition: PredicateNode?
)

internal class NativeBaseQuerySource(
    val state: NativeQueryState,
    val selected: Any,
    val rootTable: NativeTableCore,
    val runtime: NativeRuntime,
    val rootless: Boolean = false,
    val selections: List<Selection<*>> = emptyList(),
    val columns: List<NativeBaseColumn> = emptyList(),
    val cte: NativeCteSpec? = null,
    val unionParts: List<Pair<String, NativeBaseQuerySource>> = emptyList(),
    val fromSource: NativeBaseQuerySource? = null
) {
    fun renderSql(
        extraJoinTable: String? = null,
        extraJoinCondition: PredicateNode? = null
    ): SqlCommand {
        if (unionParts.isNotEmpty()) {
            val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
            context.appendCommand(renderSingleSql(extraJoinTable, extraJoinCondition))
            for ((operator, part) in unionParts) {
                context.append(" ").append(operator).append(" ")
                context.appendCommand(part.renderSql())
            }
            return context.buildCommand()
        }
        return renderSingleSql(extraJoinTable, extraJoinCondition)
    }

    private fun renderSingleSql(
        extraJoinTable: String? = null,
        extraJoinCondition: PredicateNode? = null
    ): SqlCommand {
        val state = state
        val selections = columns.mapIndexed { i, column ->
            val node = when {
                column.table != null && column.prop != null -> column.table.columnNode(column.prop)
                column.selection is org.babyfish.jimmer.sql.kt.ast.expression.KExpression<*> ->
                    (column.selection as org.babyfish.jimmer.sql.kt.ast.expression.KExpression<*>).nativeNode
                else -> throw IllegalStateException("Unsupported base query selection: ${column.selection}")
            }
            NativeAliasedExpressionNode(node, "c${i + 1}")
        }
        val builder = SelectQueryBuilder(selections, state.runtime.dialectName, bindLimitAsInt = true)
        if (state.distinct) builder.distinct()
        if (fromSource != null) {
            builder.from(fromSource.renderSql(), state.rootTable.alias)
            for (join in state.scope.joins) {
                builder.join(
                    nativeTableName(join.target.physicalType),
                    join.target.alias,
                    if (join.outer) JoinKind.LEFT else JoinKind.INNER,
                    join.condition
                )
            }
        } else if (!state.rootless) {
            builder.from(nativeTableName(state.rootTable.physicalType), state.rootTable.alias)
            for (join in state.scope.joins) {
                builder.join(
                    nativeTableName(join.target.physicalType),
                    join.target.alias,
                    if (join.outer) JoinKind.LEFT else JoinKind.INNER,
                    join.condition
                )
            }
            if (extraJoinTable != null) {
                builder.join(
                    extraJoinTable,
                    null,
                    JoinKind.INNER,
                    extraJoinCondition
                )
            }
        }
        var predicate: PredicateNode? = null
        for (p in state.predicates) {
            predicate = if (predicate == null) p else predicate.and(p)
        }
        builder.where(predicate)
        if (state.groupBys.isNotEmpty()) {
            builder.groupBy(*state.groupBys.toTypedArray())
        }
        for (p in state.having) builder.having(p)
        for (order in state.orders) {
            builder.orderBy(order.expression, order.descending, order.nullsFirst)
        }
        state.limit?.let { builder.limit(it.toLong()) }
        state.offset?.let { builder.offset(it) }
        builder.forUpdate(state.forUpdate)
        return builder.build()
    }

    fun renderCteSql(): SqlCommand {
        val cte = cte ?: error("Base query source is not a CTE")
        val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
        context.append("with recursive ").append(cte.name).append("(")
        for (i in 0 until cte.columnCount) {
            if (i != 0) context.append(", ")
            context.append("c").append((i + 1).toString())
        }
        context.append(") as (")
        context.appendCommand(cte.initial.renderSql())
        context.append(" union all ")
        context.appendCommand(cte.recursive.renderSql(cte.name, cte.joinCondition))
        context.append(")")
        return context.buildCommand()
    }
}

internal fun nativeBaseQueryColumns(selections: List<Selection<*>>): List<NativeBaseColumn> {
    val columns = mutableListOf<NativeBaseColumn>()
    selections.forEachIndexed { slot, selection ->
        when (selection) {
            is NativeNonNullTable<*>, is NativeNullableTable<*> -> {
                val core = if (selection is NativeNonNullTable<*>) {
                    selection.core
                } else {
                    (selection as NativeNullableTable<*>).core
                }
                for (prop in core.immutableType.props.values) {
                    if (prop.isFormula || prop.isTransient) continue
                    if (prop.isNativeEmbedded()) continue
                    val category = prop.category
                    if (category != ImmutablePropCategory.SCALAR &&
                        category != ImmutablePropCategory.SCALAR_LIST
                    ) {
                        continue
                    }
                    if (category == ImmutablePropCategory.SCALAR_LIST &&
                        isNativeIdViewProp(prop)
                    ) {
                        continue
                    }
                    columns.add(
                        NativeBaseColumn(
                            slot,
                            columns.size,
                            prop,
                            core,
                            selection,
                            nativeDbType(prop),
                            core.nullable || prop.isNullable
                        )
                    )
                }
            }
            is KExpression<*> -> {
                val node = selection.nativeNode
                columns.add(
                    NativeBaseColumn(
                        slot,
                        columns.size,
                        null,
                        null,
                        selection,
                        expressionDbType(node),
                        selection is KNullableExpression<*>
                    )
                )
            }
            else -> throw IllegalArgumentException(
                "Unsupported Native base query selection: ${selection::class}"
            )
        }
    }
    return columns
}

internal object NativeBaseQueryRegistry {
    private val sources = mutableListOf<Pair<Any, NativeBaseQuerySource>>()

    fun register(table: Any, source: NativeBaseQuerySource) {
        sources.removeAll { it.first === table }
        sources.add(table to source)
    }

    fun find(table: Any?): NativeBaseQuerySource? {
        if (table == null) return null
        return sources.firstOrNull { it.first === table }?.second
    }
}

internal open class NativeBaseQueryBuilder<E : Any>(
    private val runtime: NativeRuntime,
    private val scope: NativeQueryScope,
    private val root: NativeTableCore,
    override val table: KNonNullTable<E> = NativeNonNullTable<E>(root)
) : KMutableBaseQuery<E> {
    private val predicates = mutableListOf<PredicateNode>()
    private val groupBys = mutableListOf<ExpressionNode<*>>()
    private val having = mutableListOf<PredicateNode>()
    private val orders = mutableListOf<NativeOrder>()
    private var distinct = false
    private var limit: Int? = null
    private var offset: Long? = null
    private var forUpdate = false
    private var hint: String? = null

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
        val expression = order.expression ?: return
        var node: ExpressionNode<*> = expression.expressionNode()
        if (node is org.babyfish.jimmer.sql.ast.expr.ColumnExpression<*>) {
            val prop = root.immutableType.props[node.sql]
            if (prop != null) node = NativeColumnNode<Any>(root, prop, root.propColumn(prop))
        }
        materializeExpressionJoins(node)
        orders.add(NativeOrder(node, order.orderMode == org.babyfish.jimmer.sql.ast.query.OrderMode.DESC,
            when (order.nullOrderMode) {
                org.babyfish.jimmer.meta.NullOrderMode.NULLS_FIRST -> true
                org.babyfish.jimmer.meta.NullOrderMode.NULLS_LAST -> false
                else -> null
            }))
    }

    override fun groupBy(vararg expressions: KExpression<*>) {
        groupBys.addAll(expressions.map { it.nativeNode })
    }

    override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) if (p != null) having.add(p.nativeNode as? PredicateNode ?: error("Invalid having predicate"))
    }

    override val subQueries: KSubQueries<KNonNullTable<E>> get() = NativeSubQueries(runtime, table)
    override val wildSubQueries: KWildSubQueries<KNonNullTable<E>> get() = NativeWildSubQueries(runtime, table)

    private fun state(): NativeQueryState = NativeQueryState(
        runtime, scope, root, predicates.toList(), groupBys.toList(),
        having.toList(), orders.toList(), distinct, limit, offset, forUpdate, hint
    )

    override fun <T : Any> select(table: KNonNullTable<T>): KConfigurableBaseQuery<KNonNullTable<T>> =
        NativeConfigurableBaseQuery(state(), table, listOf(table))

    override fun <T : Any> select(table: KNullableTable<T>): KConfigurableBaseQuery<KNullableTable<T>> =
        NativeConfigurableBaseQuery(state(), table, listOf(table))

    override fun <T : KNonNullBaseTable<NT>, NT : KNullableBaseTable> select(
        projection: KBaseTableProjection<T, NT>
    ): KConfigurableBaseQuery<T> =
        NativeConfigurableBaseQuery(
            state(),
            nativeBaseTableOf<T>(projection.getSelections()),
            projection.getSelections()
        )

    override val selections: KMutableBaseQuery.Selections =
        object : KMutableBaseQuery.Selections {
            override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query1<KNonNullTable<T>, KNullableTable<T>> =
                NativeBaseQueryQuery1(state(), table, listOf(table))

            override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query1<KNullableTable<T>, KNullableTable<T>> =
                NativeBaseQueryQuery1(state(), table, listOf(table))

            override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query1<KNonNullExpression<T>, KNullableExpression<T>> =
                NativeBaseQueryQuery1(state(), expression, listOf(expression))

            override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query1<KNullableExpression<T>, KNullableExpression<T>> =
                NativeBaseQueryQuery1(state(), expression, listOf(expression))
        }
}

internal open class NativeConfigurableBaseQuery<T : org.babyfish.jimmer.sql.kt.ast.table.KPropsLike>(
    val state: NativeQueryState,
    val selected: T,
    val sourceSelections: List<Selection<*>>? = null
) : KConfigurableBaseQuery<T> {
    internal var recursiveJoinCondition: PredicateNode? = null
    internal var fromSource: NativeBaseQuerySource? = null

    internal fun source(): NativeBaseQuerySource {
        val selections: List<Selection<*>> = sourceSelections ?: when (val value = selected) {
            is NativeNonNullTable<*> -> listOf(value)
            is NativeNullableTable<*> -> listOf(value)
            is Selection<*> -> listOf(value)
            else -> emptyList()
        }
        return NativeBaseQuerySource(
            state,
            selected,
            state.rootTable,
            state.runtime,
            state.rootless,
            selections,
            nativeBaseQueryColumns(selections),
            fromSource = fromSource
        )
    }

    override fun asBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source())
        return KBaseTableSymbol(selected)
    }

    override fun asCteBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source())
        return KBaseTableSymbol(selected)
    }

    override fun union(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source(), selected).union(other)

    override fun unionAll(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source(), selected).unionAll(other)

    override fun unionAllRecursively(
        recursiveBaseQueryCreator: (KRecursiveRef<T>) -> KConfigurableBaseQuery<T>
    ): KTypedBaseQuery<T> {
        val initial = source()
        val cteAlias = "tb_1_"
        val cteOuter = buildOuterBaseTable(initial, cteAlias)
        @Suppress("UNCHECKED_CAST")
        val recursiveTable = cteOuter.table as T
        val handle = NativeRecursiveRefHandle()
        NativeRecursiveRefRegistry.register(handle, recursiveTable)
        val recursiveRef = KRecursiveRef<T>(handle)
        val recursiveQuery = recursiveBaseQueryCreator(recursiveRef)
        val recursiveNative = recursiveQuery as? NativeConfigurableBaseQuery<*>
            ?: throw IllegalStateException("Recursive base query was not created by NativeSqlClient")
        val recursiveSource = recursiveNative.source()
        if (recursiveSource.columns.size != initial.columns.size) {
            throw IllegalArgumentException(
                "Recursive base query column count mismatch: ${recursiveSource.columns.size} != ${initial.columns.size}"
            )
        }
        val cteSpec = NativeCteSpec(
            cteAlias,
            initial.columns.size,
            initial,
            recursiveSource,
            recursiveNative.recursiveJoinCondition
        )
        val cteSource = NativeBaseQuerySource(
            initial.state,
            recursiveTable,
            initial.rootTable,
            initial.runtime,
            false,
            initial.selections,
            initial.columns,
            cteSpec
        )
        return NativeCteBaseQuery(cteSource, recursiveTable)
    }

    override operator fun minus(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source(), selected).minus(other)

    override fun intersect(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source(), selected).intersect(other)
}

internal fun nativeBaseQuerySourceOf(other: KTypedBaseQuery<*>): NativeBaseQuerySource = when (other) {
    is NativeConfigurableBaseQuery<*> -> other.source()
    is NativeMergedBaseQuery<*> -> other.source
    is NativeCteBaseQuery<*> -> other.source
    else -> throw IllegalArgumentException("Unsupported base query implementation: ${other::class}")
}

internal class NativeMergedBaseQuery<T : KPropsLike>(
    val source: NativeBaseQuerySource,
    private val selected: T
) : KTypedBaseQuery<T> {
    private fun append(operator: String, other: KTypedBaseQuery<T>): NativeMergedBaseQuery<T> {
        val right = nativeBaseQuerySourceOf(other)
        val merged = NativeBaseQuerySource(
            source.state,
            source.selected,
            source.rootTable,
            source.runtime,
            source.rootless,
            source.selections,
            source.columns,
            source.cte,
            source.unionParts + (operator to right),
            source.fromSource
        )
        return NativeMergedBaseQuery<T>(merged, selected)
    }

    override fun asBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source)
        return KBaseTableSymbol(selected)
    }

    override fun asCteBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source)
        return KBaseTableSymbol(selected)
    }

    override fun union(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> = append("union", other)

    override fun unionAll(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> = append("union all", other)

    override fun unionAllRecursively(
        recursiveBaseQueryCreator: (KRecursiveRef<T>) -> KConfigurableBaseQuery<T>
    ): KTypedBaseQuery<T> =
        throw UnsupportedOperationException("Recursive base query cannot be merged with unionAll")

    override operator fun minus(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> = append("minus", other)

    override fun intersect(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> = append("intersect", other)
}

internal class NativeBaseTable1<T1 : Selection<*>, T1Nullable : Selection<*>>(
    override val _1: T1
) : KNonNullBaseTable1<T1, T1Nullable> {
    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullBaseTable1<T1, T1Nullable>, TT>
    ): TT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: kotlin.reflect.KClass<out KPropsWeakJoin<KNonNullBaseTable1<T1, T1Nullable>, TT>>
    ): TT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullBaseTable1<T1, T1Nullable>, TT>
    ): TNT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: kotlin.reflect.KClass<out KPropsWeakJoin<KNonNullBaseTable1<T1, T1Nullable>, TT>>
    ): TNT = throw UnsupportedOperationException("Native base table weak join is not implemented")
}

internal class NativeCteBaseQuery<T : KPropsLike>(
    val source: NativeBaseQuerySource,
    val selected: T
) : KTypedBaseQuery<T> {
    override fun asBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source)
        return KBaseTableSymbol(selected)
    }

    override fun asCteBaseTable(): KBaseTableSymbol<T> {
        NativeBaseQueryRegistry.register(selected, source)
        return KBaseTableSymbol(selected)
    }

    override fun union(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source, selected).union(other)

    override fun unionAll(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source, selected).unionAll(other)

    override fun unionAllRecursively(
        recursiveBaseQueryCreator: (KRecursiveRef<T>) -> KConfigurableBaseQuery<T>
    ): KTypedBaseQuery<T> =
        throw UnsupportedOperationException("Native recursive base query is not implemented")

    override operator fun minus(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source, selected).minus(other)

    override fun intersect(other: KTypedBaseQuery<T>): KTypedBaseQuery<T> =
        NativeMergedBaseQuery<T>(source, selected).intersect(other)
}

internal class NativeRecursiveRefHandle : org.babyfish.jimmer.sql.ast.table.RecursiveRef<org.babyfish.jimmer.sql.ast.table.spi.TableLike<*>>

internal object NativeRecursiveRefRegistry {
    private val entries = mutableListOf<Pair<Any, Any>>()

    fun register(ref: Any, table: Any) {
        entries.add(ref to table)
    }

    fun find(ref: Any?): Any? = entries.firstOrNull { it.first === ref }?.second
}

internal class NativeRecursiveBaseQueryBuilder<E : Any, B : KPropsLike>(
    runtime: NativeRuntime,
    scope: NativeQueryScope,
    root: NativeTableCore,
    override val recursive: B
) : NativeBaseQueryBuilder<E>(runtime, scope, root), org.babyfish.jimmer.sql.kt.ast.query.KMutableRecursiveBaseQuery<E, B>

internal class NativeBaseTableQueryBuilder<B : KPropsLike>(
    private val runtime: NativeRuntime,
    private val innerSource: NativeBaseQuerySource,
    private val scope: NativeQueryScope,
    private val root: NativeTableCore,
    override val table: B
) : KMutableBaseTableQuery<B> {
    private val predicates = mutableListOf<PredicateNode>()
    private val groupBys = mutableListOf<ExpressionNode<*>>()
    private val having = mutableListOf<PredicateNode>()
    private val orders = mutableListOf<NativeOrder>()
    private var distinct = false
    private var limit: Int? = null
    private var offset: Long? = null
    private var forUpdate = false
    private var hint: String? = null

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
        val expression = order.expression ?: return
        var node: ExpressionNode<*> = expression.expressionNode()
        if (node is org.babyfish.jimmer.sql.ast.expr.ColumnExpression<*>) {
            val prop = root.immutableType.props[node.sql]
            if (prop != null) node = NativeColumnNode<Any>(root, prop, root.propColumn(prop))
        }
        materializeExpressionJoins(node)
        orders.add(
            NativeOrder(
                node,
                order.orderMode == org.babyfish.jimmer.sql.ast.query.OrderMode.DESC,
                when (order.nullOrderMode) {
                    org.babyfish.jimmer.meta.NullOrderMode.NULLS_FIRST -> true
                    org.babyfish.jimmer.meta.NullOrderMode.NULLS_LAST -> false
                    else -> null
                }
            )
        )
    }

    override fun groupBy(vararg expressions: KExpression<*>) {
        groupBys.addAll(expressions.map { it.nativeNode })
    }

    override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) if (p != null) having.add(p.nativeNode as? PredicateNode ?: error("Invalid having predicate"))
    }

    override val subQueries: KSubQueries<B> get() = NativeSubQueries(runtime, table)
    override val wildSubQueries: KWildSubQueries<B> get() = NativeWildSubQueries(runtime, table)

    private fun state(): NativeQueryState = NativeQueryState(
        runtime, scope, root, predicates.toList(), groupBys.toList(),
        having.toList(), orders.toList(), distinct, limit, offset, forUpdate, hint,
        rootless = true
    )

    private fun <Q : NativeConfigurableBaseQuery<*>> wire(query: Q): Q {
        query.fromSource = innerSource
        return query
    }

    override fun <T : Any> select(table: KNonNullTable<T>): KConfigurableBaseQuery<KNonNullTable<T>> =
        wire(NativeConfigurableBaseQuery(state(), table, listOf(table)))

    override fun <T : Any> select(table: KNullableTable<T>): KConfigurableBaseQuery<KNullableTable<T>> =
        wire(NativeConfigurableBaseQuery(state(), table, listOf(table)))

    override fun <T : KNonNullBaseTable<NT>, NT : KNullableBaseTable> select(
        projection: KBaseTableProjection<T, NT>
    ): KConfigurableBaseQuery<T> {
        val selectionList = projection.getSelections()
        return wire(
            NativeConfigurableBaseQuery(
                state(),
                nativeBaseTableOf<T>(selectionList),
                selectionList
            )
        )
    }

    override val selections: KMutableBaseQuery.Selections =
        object : KMutableBaseQuery.Selections {
            override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query1<KNonNullTable<T>, KNullableTable<T>> =
                wire(NativeBaseQueryQuery1(state(), table, listOf(table)))

            override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query1<KNullableTable<T>, KNullableTable<T>> =
                wire(NativeBaseQueryQuery1(state(), table, listOf(table)))

            override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query1<KNonNullExpression<T>, KNullableExpression<T>> =
                wire(NativeBaseQueryQuery1(state(), expression, listOf(expression)))

            override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query1<KNullableExpression<T>, KNullableExpression<T>> =
                wire(NativeBaseQueryQuery1(state(), expression, listOf(expression)))
        }
}

internal class NativeBaseQueryQuery1<T1 : Selection<*>, T1Nullable : Selection<*>>(
    private val baseState: NativeQueryState,
    private val selection: Selection<*>,
    private val selections: List<Selection<*>>
) : NativeConfigurableBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>(
    baseState,
    NativeBaseTable1<T1, T1Nullable>(selection as T1),
    selections
), KConfigurableBaseQuery.Query1<T1, T1Nullable> {

    override fun union(other: KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>): KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>> =
        super.union(other)

    override fun unionAll(other: KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>): KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>> =
        super.unionAll(other)

    override fun unionAllRecursively(
        recursiveBaseQueryCreator: (KRecursiveRef<KNonNullBaseTable1<T1, T1Nullable>>) -> KConfigurableBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>
    ): KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>> =
        super.unionAllRecursively(recursiveBaseQueryCreator)

    override fun minus(other: KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>): KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>> =
        super.minus(other)

    override fun intersect(other: KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>>): KTypedBaseQuery<KNonNullBaseTable1<T1, T1Nullable>> =
        super.intersect(other)

    override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query2<T1, KNonNullTable<T>, T1Nullable, KNullableTable<T>> =
        NativeBaseQueryQuery2(baseState, selections + table)

    override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query2<T1, KNullableTable<T>, T1Nullable, KNullableTable<T>> =
        NativeBaseQueryQuery2(baseState, selections + table)

    override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query2<T1, KNonNullExpression<T>, T1Nullable, KNullableExpression<T>> =
        NativeBaseQueryQuery2(baseState, selections + expression)

    override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query2<T1, KNullableExpression<T>, T1Nullable, KNullableExpression<T>> =
        NativeBaseQueryQuery2(baseState, selections + expression)
}

internal class NativeBaseTable2<
        T1 : Selection<*>,
        T2 : Selection<*>,
        T1Nullable : Selection<*>,
        T2Nullable : Selection<*>
        >(
    override val _1: T1,
    override val _2: T2
) : KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable> {

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable>, TT>
    ): TT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TT : KPropsLike> weakJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: kotlin.reflect.KClass<out KPropsWeakJoin<KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable>, TT>>
    ): TT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinLambda: KPropsWeakJoinFun<KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable>, TT>
    ): TNT = throw UnsupportedOperationException("Native base table weak join is not implemented")

    override fun <TNT : KNullableBaseTable, TT : KNonNullBaseTable<TNT>> weakOuterJoin(
        targetSymbol: KBaseTableSymbol<TT>,
        weakJoinType: kotlin.reflect.KClass<out KPropsWeakJoin<KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable>, TT>>
    ): TNT = throw UnsupportedOperationException("Native base table weak join is not implemented")
}

internal class NativeBaseQueryQuery2<
        T1 : Selection<*>,
        T2 : Selection<*>,
        T1Nullable : Selection<*>,
        T2Nullable : Selection<*>
        >(
    state: NativeQueryState,
    selections: List<Selection<*>>
) : NativeConfigurableBaseQuery<KNonNullBaseTable2<T1, T2, T1Nullable, T2Nullable>>(
    state,
    NativeBaseTable2<T1, T2, T1Nullable, T2Nullable>(
        selections[0] as T1,
        selections[1] as T2
    ),
    selections
), KConfigurableBaseQuery.Query2<T1, T2, T1Nullable, T2Nullable> {

    override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query3<T1, T2, KNonNullTable<T>, T1Nullable, T2Nullable, KNullableTable<T>> =
        throw UnsupportedOperationException("Native base query 3-selection is not implemented")

    override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query3<T1, T2, KNullableTable<T>, T1Nullable, T2Nullable, KNullableTable<T>> =
        throw UnsupportedOperationException("Native base query 3-selection is not implemented")

    override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query3<T1, T2, KNonNullExpression<T>, T1Nullable, T2Nullable, KNullableExpression<T>> =
        throw UnsupportedOperationException("Native base query 3-selection is not implemented")

    override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query3<T1, T2, KNullableExpression<T>, T1Nullable, T2Nullable, KNullableExpression<T>> =
        throw UnsupportedOperationException("Native base query 3-selection is not implemented")
}

@Suppress("UNCHECKED_CAST")
internal fun <T : KPropsLike> nativeBaseTableOf(selections: List<Selection<*>>): T = when (selections.size) {
    1 -> NativeBaseTable1<Selection<*>, Selection<*>>(selections[0]) as T
    2 -> NativeBaseTable2<Selection<*>, Selection<*>, Selection<*>, Selection<*>>(
        selections[0],
        selections[1]
    ) as T
    else -> throw UnsupportedOperationException("Native base query supports up to 2 selections, got ${selections.size}")
}

internal class NativeStaticBaseQueryBuilder(
    private val runtime: NativeRuntime
) : KMutableStaticBaseQuery {
    override fun <T : KNonNullBaseTable<NT>, NT : KNullableBaseTable> select(
        projection: KBaseTableProjection<T, NT>
    ): KConfigurableBaseQuery<T> {
        val type = ImmutableType.registeredTypes().firstOrNull()
            ?: error("No immutable type is registered")
        val root = NativeTableCore(null, type, "tb_1_", false, true)
        val scope = NativeQueryScope(runtime, root)
        root.scope = scope
        scope.aliasCounter = 1
        val state = NativeQueryState(
            runtime, scope, root, emptyList(), emptyList(), emptyList(), emptyList(),
            false, null, null, false, null, rootless = true
        )
        val selectionList = projection.getSelections()
        return NativeConfigurableBaseQuery(
            state,
            nativeBaseTableOf<T>(selectionList),
            selectionList
        )
    }
}

internal class NativeOuterBaseTable(
    val table: Any,
    val cores: List<NativeTableCore>
)

internal fun buildOuterBaseTable(
    source: NativeBaseQuerySource,
    outerAlias: String
): NativeOuterBaseTable {
    if (source.selections.size == 1) {
        val only = source.selections[0]
        if (only === source.selected) {
            when (only) {
                is NativeNonNullTable<*> -> {
                    val core = NativeTableCore(
                        null,
                        only.core.immutableType,
                        outerAlias,
                        false,
                        false
                    )
                    core.columnAliasOverrides = source.columns.associate {
                        it.prop!!.name to "c${it.index + 1}"
                    }
                    return NativeOuterBaseTable(
                        NativeNonNullTable<Any>(core),
                        listOf(core)
                    )
                }
                is NativeNullableTable<*> -> {
                    val core = NativeTableCore(
                        null,
                        only.core.immutableType,
                        outerAlias,
                        true,
                        false
                    )
                    core.columnAliasOverrides = source.columns.associate {
                        it.prop!!.name to "c${it.index + 1}"
                    }
                    return NativeOuterBaseTable(
                        NativeNullableTable<Any>(core),
                        listOf(core)
                    )
                }
            }
        }
    }
    val slotValues = ArrayList<Any>(source.selections.size)
    val cores = mutableListOf<NativeTableCore>()
    for ((slot, selection) in source.selections.withIndex()) {
        val columns = source.columns.filter { it.slot == slot }
        when (selection) {
            is NativeNonNullTable<*> -> {
                val core = NativeTableCore(
                    null,
                    selection.core.immutableType,
                    outerAlias,
                    false,
                    false
                )
                core.columnAliasOverrides = columns.associate { it.prop!!.name to "c${it.index + 1}" }
                cores.add(core)
                slotValues.add(NativeNonNullTable<Any>(core))
            }
            is NativeNullableTable<*> -> {
                val core = NativeTableCore(
                    null,
                    selection.core.immutableType,
                    outerAlias,
                    true,
                    false
                )
                core.columnAliasOverrides = columns.associate { it.prop!!.name to "c${it.index + 1}" }
                cores.add(core)
                slotValues.add(NativeNullableTable<Any>(core))
            }
            is KExpression<*> -> {
                val column = columns.firstOrNull()
                    ?: throw IllegalStateException("Base query expression has no output column")
                val node = NativeBaseColumnRefNode(outerAlias, column.index + 1, column.dbType)
                @Suppress("UNCHECKED_CAST")
                val expressionNode = node as ExpressionNode<Any>
                val expression: Any = if (selection is KNullableExpression<*>) {
                    NativeNullableKExpression<Any>(expressionNode)
                } else {
                    NativeNonNullKExpression<Any>(expressionNode)
                }
                slotValues.add(expression)
            }
            else -> throw IllegalArgumentException(
                "Unsupported Native base query selection: ${selection::class}"
            )
        }
    }
    val table: Any = when (slotValues.size) {
        1 -> NativeBaseTable1<Selection<*>, Selection<*>>(
            slotValues[0] as Selection<*>
        )
        2 -> NativeBaseTable2<Selection<*>, Selection<*>, Selection<*>, Selection<*>>(
            slotValues[0] as Selection<*>,
            slotValues[1] as Selection<*>
        )
        else -> throw UnsupportedOperationException(
            "Native base query supports up to 2 selections, got ${slotValues.size}"
        )
    }
    return NativeOuterBaseTable(table, cores)
}
