package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.expr.BinaryOperator
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.NullCheckPredicate
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullProps
import org.babyfish.jimmer.sql.kt.filter.KFilter
import org.babyfish.jimmer.sql.kt.filter.KFilterArgs
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import kotlin.reflect.KClass

internal class NativeFilterArgsImpl<E : Any>(
    val runtime: NativeRuntime,
    val scope: NativeQueryScope,
    val core: NativeTableCore,
    override val table: KNonNullProps<E>
) : KFilterArgs<E> {

    val predicates = mutableListOf<PredicateNode>()

    override val subQueries: KSubQueries<KNonNullProps<E>>
        get() = NativeSubQueries(runtime, table)

    override val wildSubQueries: KWildSubQueries<KNonNullProps<E>>
        get() = NativeWildSubQueries(runtime, table)

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? PredicateNode
                    ?: throw IllegalArgumentException("Predicate expression must be a PredicateNode")
                materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override fun orderBy(vararg expressions: KExpression<*>?) {
        // Filters may sort in Jimmer; Native keeps only predicates for now.
    }

    override fun orderBy(vararg orders: Order?) {}

    override fun orderBy(orders: List<Order?>) {}
}

internal fun nativeLogicalDeletedBehavior(
    runtime: NativeRuntime,
    type: ImmutableType,
    prop: org.babyfish.jimmer.meta.ImmutableProp
): LogicalDeletedBehavior {
    val configured = runtime.filtersManager?.let { fm ->
        fm.getBehavior(prop).takeIf { it != LogicalDeletedBehavior.DEFAULT }
            ?: fm.getBehavior(type).takeIf { it != LogicalDeletedBehavior.DEFAULT }
    }
    return configured
        ?: runtime.configuration.logicalDeletedBehavior.takeIf { it != LogicalDeletedBehavior.DEFAULT }
        ?: LogicalDeletedBehavior.DEFAULT
}

internal fun nativeLogicalDeletedPredicateFor(
    table: NativeTableCore,
    prop: org.babyfish.jimmer.meta.ImmutableProp,
    behavior: LogicalDeletedBehavior
): PredicateNode? {
    if (behavior == LogicalDeletedBehavior.IGNORED) return null
    val column = if (prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) {
        nativeAssociationColumnName(prop)
    } else {
        nativeColumnName(prop)
    }
    val node = NativeColumnNode<Any>(table, prop, column)
    val isReversed = behavior == LogicalDeletedBehavior.REVERSED
    if (prop.isNullable) {
        return NullCheckPredicate(node, isReversed)
    }
    val initial = nativeLogicalDeletedInitial(prop)
    val isBoolean = prop.elementClass.simpleName == "Boolean"
    val value: Any? = if (initial is Enum<*>) {
        prop.enumSqlNames?.getOrNull(initial.ordinal) ?: initial.name
    } else {
        initial
    }
    return if (isBoolean) {
        ComparisonPredicate(
            node,
            if (isReversed) BinaryOperator.EQ else BinaryOperator.NE,
            ConstantExpression(nativeLogicalDeletedValue(prop), nativeDbType(prop))
        )
    } else {
        ComparisonPredicate(
            node,
            if (isReversed) BinaryOperator.NE else BinaryOperator.EQ,
            ConstantExpression(value, nativeDbType(prop))
        )
    }
}

internal fun collectEntityFilterPredicates(
    runtime: NativeRuntime,
    scope: NativeQueryScope,
    table: NativeTableCore,
    type: ImmutableType,
    includeLogicalDeleted: Boolean = true
): List<PredicateNode> {
    if (!type.isEntity) return emptyList()
    val result = mutableListOf<PredicateNode>()
    val key = "${table.alias}:${type.kotlinClass.qualifiedName}"
    if (!scope.filteringTables.add(key)) return result
    try {
        val filters = runtime.filtersManager
        if (filters != null) {
            @Suppress("UNCHECKED_CAST")
            val filter = filters.getFilter(type.kotlinClass as KClass<Any>) as KFilter<Any>?
            if (filter != null) {
                val args = NativeFilterArgsImpl(
                    runtime,
                    scope,
                    table,
                    NativeNonNullTable<Any>(table) as KNonNullProps<Any>
                )
                filter.filter(args)
                result.addAll(args.predicates)
            }
        }
        if (includeLogicalDeleted) {
            val logicalProp = type.logicalDeletedProp
            if (logicalProp != null) {
                val behavior = nativeLogicalDeletedBehavior(runtime, type, logicalProp)
                nativeLogicalDeletedPredicateFor(table, logicalProp, behavior)?.let { result.add(it) }
            }
        }
    } finally {
        scope.filteringTables.remove(key)
    }
    return result
}

internal fun combinePredicates(
    left: PredicateNode?,
    right: PredicateNode?
): PredicateNode? = when {
    left == null -> right
    right == null -> left
    else -> org.babyfish.jimmer.sql.ast.expr.LogicalPredicate("and", left, right)
}

internal fun combinedPredicates(predicates: List<PredicateNode>): PredicateNode? {
    var result: PredicateNode? = null
    for (predicate in predicates) {
        result = combinePredicates(result, predicate)
    }
    return result
}
