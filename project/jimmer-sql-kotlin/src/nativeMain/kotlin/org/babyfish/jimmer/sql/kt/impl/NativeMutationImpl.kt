package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.DraftConsumer
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.runtime.Internal
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.BinaryExpression
import org.babyfish.jimmer.sql.ast.expr.BinaryOperator
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.DeleteBuilder
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.InsertBuilder
import org.babyfish.jimmer.sql.ast.expr.JoinKind
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.expr.UpdateBuilder
import org.babyfish.jimmer.sql.ast.expr.UpsertBuilder
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.SimpleSaveResult
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.compat.PlatformStream
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullablePropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.SubQueryExistsPredicate
import org.babyfish.jimmer.sql.kt.ast.expression.SubQueryInPredicate
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.mutation.KMutableDelete
import org.babyfish.jimmer.sql.kt.ast.mutation.KMutableUpdate
import org.babyfish.jimmer.sql.kt.ast.mutation.KMutableUpdateReturning
import org.babyfish.jimmer.sql.kt.ast.mutation.impl.KBatchSaveResultImpl
import org.babyfish.jimmer.sql.kt.ast.mutation.impl.KSimpleSaveResultImpl
import org.babyfish.jimmer.sql.kt.ast.query.KFilterable
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTableEx
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.runtime.TupleMapper
import kotlin.reflect.KClass

private fun nativeDialectClassName(runtime: NativeRuntime): String {
    runtime.configuration.dialect::class.qualifiedName?.let { return it }
    return when (runtime.dialectName) {
        "sqlite" -> "org.babyfish.jimmer.sql.dialect.SQLiteDialect"
        "postgresql" -> "org.babyfish.jimmer.sql.dialect.PostgresDialect"
        "mysql" -> "org.babyfish.jimmer.sql.dialect.MySqlDialect"
        "mysql5" -> "org.babyfish.jimmer.sql.dialect.MySql5Dialect"
        "mariadb" -> "org.babyfish.jimmer.sql.dialect.MariaDbDialect"
        "h2" -> "org.babyfish.jimmer.sql.dialect.H2Dialect"
        else -> runtime.configuration.dialect::class.simpleName ?: "Dialect"
    }
}

private class MySqlDerivedSubQueryNode(
    private val inner: NativeSubQueryNode
) : ExpressionNode<Any?> {
    override fun render(context: org.babyfish.jimmer.sql.db.SqlRenderContext) {
        context.append("select * from (")
        inner.render(context)
        context.append(") as __jimmer_subquery")
    }
}

@Suppress("UNCHECKED_CAST")
private fun wrapMySqlTargetSubQueries(predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode):
    org.babyfish.jimmer.sql.ast.expr.PredicateNode = when (predicate) {
    is org.babyfish.jimmer.sql.ast.expr.InPredicate<*> -> {
        val node = predicate as org.babyfish.jimmer.sql.ast.expr.InPredicate<Any>
        org.babyfish.jimmer.sql.ast.expr.InPredicate(
            node.expression,
            node.values.map { value ->
                if (value is NativeSubQueryNode) MySqlDerivedSubQueryNode(value) else value
            } as List<ExpressionNode<Any>>,
            node.negated,
            node.nullable
        )
    }
    is SubQueryInPredicate -> {
        val query = predicate.query
        SubQueryInPredicate(
            predicate.left,
            if (query is NativeSubQueryNode) MySqlDerivedSubQueryNode(query) else query,
            predicate.negated
        )
    }
    is SubQueryExistsPredicate -> {
        val query = predicate.query
        SubQueryExistsPredicate(
            if (query is NativeSubQueryNode) MySqlDerivedSubQueryNode(query) else query,
            predicate.negated
        )
    }
    is org.babyfish.jimmer.sql.ast.expr.LogicalPredicate ->
        org.babyfish.jimmer.sql.ast.expr.LogicalPredicate(
            predicate.operator,
            wrapMySqlTargetSubQueries(predicate.left),
            wrapMySqlTargetSubQueries(predicate.right)
        )
    is org.babyfish.jimmer.sql.ast.expr.NotPredicate ->
        org.babyfish.jimmer.sql.ast.expr.NotPredicate(
            wrapMySqlTargetSubQueries(predicate.expression)
        )
    else -> predicate
}

private class SimpleExecutable<T>(private val block: (SqlConnection?) -> T) : KExecutable<T> {
    override fun execute(con: SqlConnection?): T = block(con)
}

private class SelectionExecutable<T>(
    private val block: (SqlConnection?) -> List<T>
) : KSelectionExecutable<T> {
    override fun execute(con: SqlConnection?): List<T> = block(con)
    override fun stream(con: SqlConnection?): PlatformStream<T> {
        block(con)
        return object : PlatformStream<T> {}
    }
}

internal open class NativeUpdateImpl<E : Any>(
    protected val runtime: NativeRuntime,
    protected val type: ImmutableType,
    override val table: KNonNullTableEx<E>
) : KMutableUpdate<E> {
    protected val rootCore: NativeTableCore = (table as NativeNonNullTable<E>).core
    private val scope = rootCore.scope ?: NativeQueryScope(runtime, rootCore)
    protected val predicates = mutableListOf<org.babyfish.jimmer.sql.ast.expr.PredicateNode>()
    private val assignments = mutableListOf<Pair<String, ExpressionNode<*>>>()

    override fun setTypeMatchMode(mode: org.babyfish.jimmer.sql.ast.TypeMatchMode) {}
    override fun jdbc(block: org.babyfish.jimmer.sql.kt.ast.KJdbcOptionsDsl.() -> Unit) {}

    private fun columnOf(path: KPropExpression<*>): String {
        val node = (path as? org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression<*>)?.node
            as? NativeColumnNode<*>
            ?: throw IllegalArgumentException("Update target must be a table property expression")
        return node.column
    }

    private fun normalizeValue(prop: ImmutableProp?, value: Any?): Any? {
        if (value is Enum<*>) {
            return prop?.enumSqlNames?.getOrNull(value.ordinal) ?: value.name
        }
        return value
    }

    private fun normalizeNode(prop: ImmutableProp?, node: ExpressionNode<*>): ExpressionNode<*> {
        if (node is ConstantExpression<*> && node.value is Enum<*>) {
            return ConstantExpression(
                normalizeValue(prop, node.value),
                nativeDbType(prop)
            )
        }
        return node
    }

    override fun <X : Any> set(path: KNonNullPropExpression<X>, value: KNonNullExpression<X>) {
        val prop = (path as NativeNonNullPropExpression<X>).prop
        assignments.add(columnOf(path) to normalizeNode(prop, value.nativeNode as ExpressionNode<*>))
    }

    override fun <X : Any> set(path: KNonNullPropExpression<X>, value: X) {
        val prop = (path as NativeNonNullPropExpression<X>).prop
        assignments.add(columnOf(path) to ConstantExpression(normalizeValue(prop, value), nativeDbType(prop)))
    }

    override fun <X : Any> set(path: KNullablePropExpression<X>, value: KExpression<X>) {
        val prop = (path as NativeNullablePropExpression<X>).prop
        assignments.add(columnOf(path) to normalizeNode(prop, value.nativeNode as ExpressionNode<*>))
    }

    override fun <X : Any> set(path: KNullableExpression<X>, value: X?) {
        val node = (path as? org.babyfish.jimmer.sql.kt.ast.expression.NativeNullableKExpression<*>)?.node
            as? NativeColumnNode<*>
            ?: throw IllegalArgumentException("Update target must be a table property expression")
        assignments.add(node.column to ConstantExpression(normalizeValue(node.prop, value), nativeDbType(node.prop)))
    }

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? org.babyfish.jimmer.sql.ast.expr.PredicateNode ?: error("Invalid predicate")
                materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override val subQueries: KSubQueries<KNonNullTableEx<E>>
        get() = NativeSubQueries(runtime, table)
    override val wildSubQueries: KWildSubQueries<KNonNullTableEx<E>>
        get() = NativeWildSubQueries(runtime, table)

    fun executeUpdate(con: SqlConnection?): Int {
        if (assignments.isEmpty()) return 0
        val mysqlStyle = runtime.dialectName == "mysql" || runtime.dialectName == "mariadb"
        val joins = scope.joins
        val outerJoin = joins.firstOrNull { it.source === rootCore && it.outer }
        if (outerJoin != null && !mysqlStyle) {
            val prop = outerJoin.prop
            val display = if (prop != null) {
                "${prop.declaringType.kotlinClass.simpleName}.${prop.name}(left)"
            } else {
                "unknown(left)"
            }
            val dialectName = nativeDialectClassName(runtime)
            throw ExecutionException(
                "The first level table joins cannot be outer join because current dialect " +
                    "'$dialectName' indicates that the first level table joins in update statement must be " +
                    "rendered as 'from' clause, but there is a first level table join whose " +
                    "join type is outer: '$display'."
            )
        }
        val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
        context.append("update ").append(nativeTableName(rootCore.physicalType))
        if (rootCore.alias.isNotEmpty()) {
            context.append(" as ").append(rootCore.alias)
        }
        val wherePredicates = mutableListOf<org.babyfish.jimmer.sql.ast.expr.PredicateNode>()
        wherePredicates.addAll(
            if (mysqlStyle) predicates.map { wrapMySqlTargetSubQueries(it) } else predicates
        )
        wherePredicates.addAll(
            collectEntityFilterPredicates(runtime, scope, rootCore, type)
        )
        val updateIds = mutableListOf<Any>()
        fun collectUpdateIds(node: org.babyfish.jimmer.sql.ast.expr.PredicateNode) {
            when (node) {
                is org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate -> {
                    val left = node.left as? NativeColumnNode<*>
                    val right = node.right as? ConstantExpression<*>
                    if (node.operator == BinaryOperator.EQ &&
                        left?.prop === type.idProp &&
                        right?.value != null
                    ) {
                        updateIds.add(right.value)
                    }
                }
                is org.babyfish.jimmer.sql.ast.expr.LogicalPredicate -> {
                    if (node.operator.equals("and", ignoreCase = true)) {
                        collectUpdateIds(node.left)
                        collectUpdateIds(node.right)
                    }
                }
            }
        }
        predicates.forEach(::collectUpdateIds)
        if (mysqlStyle && joins.isNotEmpty()) {
            for (join in joins) {
                context.append(if (join.outer) " left join " else " inner join ")
                context.append(nativeTableName(join.target.physicalType))
                    .append(" ").append(join.target.alias)
                join.condition?.let { condition ->
                    context.append(" on ")
                    condition.render(context)
                }
            }
            context.append(" set ")
            assignments.forEachIndexed { index, (column, node) ->
                if (index != 0) context.append(", ")
                if (rootCore.alias.isNotEmpty()) {
                    context.append(rootCore.alias).append(".")
                }
                context.append(column).append(" = ")
                node.render(context)
            }
        } else {
            context.append(" set ")
            assignments.forEachIndexed { index, (column, node) ->
                if (index != 0) context.append(", ")
                context.append(column).append(" = ")
                node.render(context)
            }
            if (joins.isNotEmpty()) {
                val first = joins.first()
                context.append(" from ")
                context.append(nativeTableName(first.target.physicalType))
                    .append(" ").append(first.target.alias)
                for (join in joins.drop(1)) {
                    if (join.source === rootCore) {
                        context.append(" cross join ")
                        context.append(nativeTableName(join.target.physicalType))
                            .append(" ").append(join.target.alias)
                        join.condition?.let { wherePredicates.add(it) }
                    } else {
                        context.append(if (join.outer) " left join " else " inner join ")
                        context.append(nativeTableName(join.target.immutableType))
                            .append(" ").append(join.target.alias)
                        join.condition?.let { condition ->
                            context.append(" on ")
                            condition.render(context)
                        }
                    }
                }
                for (join in joins) {
                    if (join.source === rootCore) {
                        join.condition?.let { wherePredicates.add(it) }
                    }
                }
            }
        }
        if (wherePredicates.isNotEmpty()) {
            context.append(" where ")
            var combined: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
            for (predicate in wherePredicates) {
                combined = if (combined == null) predicate else combined.and(predicate)
            }
            combined!!.render(context)
        }
        val updated = runtime.update(con, context.buildCommand())
        if (updated > 0) {
            for (id in updateIds) {
                runtime.triggers?.fireEntityEvict(
                    type,
                    id,
                    runtime.eventConnection(con),
                    null
                )
            }
        }
        return updated
    }
}

internal class NativeUpdateReturningImpl<E : Any>(
    runtime: NativeRuntime,
    type: ImmutableType,
    table: KNonNullTableEx<E>
) : NativeUpdateImpl<E>(runtime, type, table), KMutableUpdateReturning<E> {

    private fun <R> returningExec(selection: Selection<R>): KSelectionExecutable<R> {
        val plan = selectionPlanOf(selection)
        return SelectionExecutable { con ->
            executeUpdate(con)
            val state = NativeQueryState(
                runtime, rootCore.scope ?: NativeQueryScope(runtime, rootCore), rootCore,
                predicates.toList(), emptyList(), emptyList(), emptyList(), false, null, null, false, null
            )
            val query = NativeRootQueryImpl<KNonNullTableEx<E>, R>(
                state, listOf(plan), { it[0] as R }, table
            )
            query.execute(con)
        }
    }

    override fun <T> returning(selection: Selection<T>): KSelectionExecutable<T> = returningExec(selection)

    private fun <R> returningMany(vararg selections: Selection<*>, creator: (Array<Any?>) -> R): KSelectionExecutable<R> {
        val plans = selections.map { selectionPlanOf(it) }
        var offset = 0
        return SelectionExecutable { con ->
            executeUpdate(con)
            val state = NativeQueryState(
                runtime, rootCore.scope ?: NativeQueryScope(runtime, rootCore), rootCore,
                predicates.toList(), emptyList(), emptyList(), emptyList(), false, null, null, false, null
            )
            val query = NativeRootQueryImpl<KNonNullTableEx<E>, R>(
                state, plans,
                { values -> creator(values.toTypedArray()) },
                table
            )
            query.execute(con).map { it as R }
        }
    }

    override fun <T1, T2> returning(s1: Selection<T1>, s2: Selection<T2>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple2<T1, T2>> =
        returningMany(s1, s2) { org.babyfish.jimmer.sql.ast.tuple.Tuple2(it[0] as T1, it[1] as T2) }

    override fun <T1, T2, T3> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple3<T1, T2, T3>> =
        returningMany(s1, s2, s3) { org.babyfish.jimmer.sql.ast.tuple.Tuple3(it[0] as T1, it[1] as T2, it[2] as T3) }

    override fun <T1, T2, T3, T4> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple4<T1, T2, T3, T4>> =
        returningMany(s1, s2, s3, s4) { org.babyfish.jimmer.sql.ast.tuple.Tuple4(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4) }

    override fun <T1, T2, T3, T4, T5> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple5<T1, T2, T3, T4, T5>> =
        returningMany(s1, s2, s3, s4, s5) { org.babyfish.jimmer.sql.ast.tuple.Tuple5(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5) }

    override fun <T1, T2, T3, T4, T5, T6> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple6<T1, T2, T3, T4, T5, T6>> =
        returningMany(s1, s2, s3, s4, s5, s6) { org.babyfish.jimmer.sql.ast.tuple.Tuple6(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6) }

    override fun <T1, T2, T3, T4, T5, T6, T7> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        returningMany(s1, s2, s3, s4, s5, s6, s7) { org.babyfish.jimmer.sql.ast.tuple.Tuple7(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        returningMany(s1, s2, s3, s4, s5, s6, s7, s8) { org.babyfish.jimmer.sql.ast.tuple.Tuple8(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>, s9: Selection<T9>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        returningMany(s1, s2, s3, s4, s5, s6, s7, s8, s9) { org.babyfish.jimmer.sql.ast.tuple.Tuple9(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8, it[8] as T9) }

    override fun <T> returning(mapper: TupleMapper<T>): KSelectionExecutable<T> {
        val selections = mapper.getSelections()
        return returningMany(*selections.toTypedArray()) { mapper.createTuple(it) }
    }
}

internal class NativeDeleteImpl<E : Any>(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    override val table: KNonNullTableEx<E>
) : KMutableDelete<E> {
    private val rootCore: NativeTableCore = (table as NativeNonNullTable<E>).core
    private val scope = rootCore.scope ?: NativeQueryScope(runtime, rootCore)
    private val predicates = mutableListOf<org.babyfish.jimmer.sql.ast.expr.PredicateNode>()
    private var dissociationDisabled: Boolean = false
    private var mode: DeleteMode = DeleteMode.AUTO
    private val dissociateActions = mutableMapOf<ImmutableProp, org.babyfish.jimmer.sql.DissociateAction>()

    override fun disableDissociation() {
        dissociationDisabled = true
    }
    override fun setMode(mode: DeleteMode) { this.mode = mode }
    override fun setTypeMatchMode(mode: org.babyfish.jimmer.sql.ast.TypeMatchMode) {}

    fun setDissociateAction(prop: ImmutableProp, action: org.babyfish.jimmer.sql.DissociateAction) {
        dissociateActions[prop] = action
    }

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) {
            if (p != null) {
                val node = p.nativeNode as? org.babyfish.jimmer.sql.ast.expr.PredicateNode ?: error("Invalid predicate")
                materializeExpressionJoins(node)
                this.predicates.add(node)
            }
        }
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override val subQueries: KSubQueries<KNonNullTableEx<E>>
        get() = NativeSubQueries(runtime, table)
    override val wildSubQueries: KWildSubQueries<KNonNullTableEx<E>>
        get() = NativeWildSubQueries(runtime, table)

    fun executeDeleteResult(con: SqlConnection?): Map<AffectedTable, Int> {
        val affected = linkedMapOf<AffectedTable, Int>()
        executeDeleteInternal(con, affected)
        return affected
    }

    fun executeDelete(con: SqlConnection?): Int =
        executeDeleteResult(con).values.sum()

    private fun addAffected(affected: MutableMap<AffectedTable, Int>, table: AffectedTable, count: Int) {
        if (count == 0) return
        affected[table] = (affected[table] ?: 0) + count
    }

    private fun executeDeleteInternal(con: SqlConnection?, affected: MutableMap<AffectedTable, Int>): Int {
        val idProp = type.idProp
        val logicalProp = type.logicalDeletedProp
        val inheritanceInfo = type.inheritanceInfo
        val discriminatorProp = inheritanceInfo?.discriminatorProp?.let { p ->
            type.props[p.name] ?: p
        }
        val discriminatorValue = type.discriminatorValue
        val autoDiscriminatorPredicate = if (inheritanceInfo != null &&
            type !== inheritanceInfo.rootType &&
            discriminatorProp != null &&
            discriminatorValue != null
        ) {
            org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                rootCore.columnNode(discriminatorProp),
                BinaryOperator.EQ,
                ConstantExpression(discriminatorValue, nativeDbType(discriminatorProp))
            )
        } else {
            null
        }
        val joinedInheritance = inheritanceInfo != null &&
            inheritanceInfo.strategy == org.babyfish.jimmer.sql.InheritanceType.JOINED
        val joinedDerived = joinedInheritance && inheritanceInfo!!.rootType !== type
        val joinedRoot = joinedInheritance && inheritanceInfo!!.rootType === type
        val logicalEvictIds: List<Any?>? = if (predicates.isEmpty()) {
            null
        } else {
            fun extractIds(predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode): List<Any?>? =
                when (predicate) {
                    is org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate -> {
                        val left = predicate.left as? NativeColumnNode<*>
                        val right = predicate.right as? ConstantExpression<*>
                        if (predicate.operator == BinaryOperator.EQ &&
                            left?.prop === idProp &&
                            right != null
                        ) {
                            listOf(right.value)
                        } else {
                            null
                        }
                    }
                    is org.babyfish.jimmer.sql.ast.expr.LogicalPredicate -> {
                        if (predicate.operator.equals("and", ignoreCase = true)) {
                            val l = extractIds(predicate.left) ?: return null
                            val r = extractIds(predicate.right) ?: return null
                            l + r
                        } else {
                            null
                        }
                    }
                    else -> null
                }
            var combined: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
            for (p in predicates) {
                combined = if (combined == null) p else combined.and(p)
            }
            combined?.let(::extractIds)
        }
        if (logicalProp != null && mode != DeleteMode.PHYSICAL) {
            val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
            context.append("update ").append(nativeTableName(type))
            if (rootCore.alias.isNotEmpty()) {
                context.append(" as ").append(rootCore.alias)
            }
            context.append(" set ").append(nativeColumnName(logicalProp)).append(" = ")
            context.bind(nativeLogicalDeletedValue(logicalProp), nativeDbType(logicalProp))
            val deletePredicates = mutableListOf<org.babyfish.jimmer.sql.ast.expr.PredicateNode>()
            deletePredicates.addAll(predicates)
            deletePredicates.addAll(collectEntityFilterPredicates(runtime, scope, rootCore, type))
            autoDiscriminatorPredicate?.let { deletePredicates.add(it) }
            var combined: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
            for (p in deletePredicates) combined = if (combined == null) p else combined.and(p)
            if (combined != null) {
                context.append(" where ")
                combined!!.render(context)
            }
            val count = runtime.update(con, context.buildCommand())
            addAffected(affected, AffectedTable.of(type), count)
            if (count > 0) {
                logicalEvictIds?.forEach { id ->
                    runtime.triggers?.fireEntityEvict(
                        type,
                        id,
                        runtime.eventConnection(con),
                        null
                    )
                }
            }
            return count
        }
        val effectivePredicates = predicates + collectEntityFilterPredicates(
            runtime,
            scope,
            rootCore,
            type
        )
        val renderedPredicates = if (autoDiscriminatorPredicate != null) {
            effectivePredicates + autoDiscriminatorPredicate
        } else {
            effectivePredicates
        }
        val joins = scope.joins
        val middleProps = if (dissociationDisabled) {
            emptyList()
        } else {
            type.props.values.filter {
                it.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST &&
                    (it.middleTableName != null || it.mappedBy?.middleTableName != null)
            }
        }
        val childActions = if (dissociationDisabled) emptyList() else {
            org.babyfish.jimmer.meta.ImmutableType.registeredTypes().flatMap { childType ->
                childType.props.values.filter { childProp ->
                    childProp.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE &&
                        childProp.targetType === type
                }.mapNotNull { childProp ->
                    val action = dissociateActions[childProp] ?: childProp.dissociateAction
                    if (action == org.babyfish.jimmer.sql.DissociateAction.SET_NULL ||
                        action == org.babyfish.jimmer.sql.DissociateAction.DELETE ||
                        action == org.babyfish.jimmer.sql.DissociateAction.CHECK
                    ) {
                        Triple(childType, childProp, action)
                    } else {
                        null
                    }
                }
            }
        }
        val cascades = childActions
            .filter { it.third == org.babyfish.jimmer.sql.DissociateAction.DELETE }
            .map { it.first to it.second }
        val mustResolveIds = joinedInheritance || joins.isNotEmpty() || middleProps.isNotEmpty() || childActions.isNotEmpty()
        fun extractExactIdConstraint(predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode): List<Any?>? =
            when (predicate) {
                is org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate -> {
                    val left = predicate.left as? NativeColumnNode<*>
                    val right = predicate.right as? ConstantExpression<*>
                    if (predicate.operator == BinaryOperator.EQ &&
                        left?.table === rootCore &&
                        left.prop === idProp &&
                        right != null
                    ) {
                        listOf(right.value)
                    } else {
                        null
                    }
                }
                is org.babyfish.jimmer.sql.ast.expr.InPredicate<*> -> {
                    val left = predicate.expression as? NativeColumnNode<*>
                    if (left?.table === rootCore && left.prop === idProp) {
                        predicate.values.map { value ->
                            (value as? ConstantExpression<*>)?.value
                                ?: return null
                        }
                    } else {
                        null
                    }
                }
                is org.babyfish.jimmer.sql.ast.expr.LogicalPredicate -> {
                    if (predicate.operator.equals("and", ignoreCase = true)) {
                        val left = extractExactIdConstraint(predicate.left) ?: return null
                        val right = extractExactIdConstraint(predicate.right) ?: return null
                        left + right
                    } else {
                        null
                    }
                }
                else -> null
            }
        val directIds: List<Any?>? = if (joins.isEmpty()) {
            var combined: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
            for (p in effectivePredicates) {
                combined = if (combined == null) p else combined.and(p)
            }
            combined?.let { extractExactIdConstraint(it) }
        } else {
            null
        }
        val evictIds: List<Any?>? = if (joins.isEmpty()) {
            var combined: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
            for (p in predicates) {
                combined = if (combined == null) p else combined.and(p)
            }
            combined?.let { extractExactIdConstraint(it) }
        } else {
            null
        }
        var ids: List<Any?>? = null
        if (mustResolveIds) {
            if (directIds != null) {
                ids = directIds
            } else {
                val builder = SelectQueryBuilder(
                    listOf(NativeColumnNode<Any>(rootCore, idProp, nativeColumnName(idProp))),
                    runtime.dialectName
                )
                builder.from(nativeTableName(rootCore.physicalType), rootCore.alias)
                if (joins.isNotEmpty()) {
                    builder.distinct()
                    for (join in joins) {
                        builder.join(
                            nativeTableName(join.target.physicalType),
                            join.target.alias,
                            if (join.outer) JoinKind.LEFT else JoinKind.INNER,
                            join.condition
                        )
                    }
                }
                var predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
                for (p in renderedPredicates) predicate = if (predicate == null) p else predicate.and(p)
                builder.where(predicate)
                val columns = listOf(
                    NativeSelectColumn(NativeColumnNode<Any>(rootCore, idProp, nativeColumnName(idProp)), idProp)
                )
                val rows = runtime.queryRows(con, builder.build(), columns)
                ids = rows.map { convertNativeValue(it[0], idProp.elementClass) }
                if (ids.isEmpty() && !dissociationDisabled) {
                    return 0
                }
            }
        }
        var count = 0
        if (!dissociationDisabled) {
            for (prop in middleProps) {
                val metadata = NativeAssociationMetadata.of(prop)
                val resolvedIds = ids ?: emptyList()
                if (resolvedIds.isEmpty()) continue
                val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
                context.append("delete from ").append(metadata.middleTable)
                    .append(" where ").append(metadata.sourceColumn).append(" in (")
                resolvedIds.forEachIndexed { index, id ->
                    if (index != 0) context.append(", ")
                    context.bind(id, nativeDbType(idProp))
                }
                context.append(")")
                val deletedMiddle = runtime.update(con, context.buildCommand())
                count += deletedMiddle
                addAffected(affected, AffectedTable.of(prop), deletedMiddle)
            }
        }
        val resolvedIds = ids
        if (resolvedIds != null && resolvedIds.isNotEmpty()) {
            for ((childType, childProp, action) in childActions) {
                val fkType = nativeDbType(childProp.targetType.idProp)
                if (action == org.babyfish.jimmer.sql.DissociateAction.SET_NULL) {
                    val updateContext = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
                    val column = nativeAssociationColumnName(childProp)
                    updateContext.append("update ").append(nativeTableName(childType))
                        .append(" set ").append(column).append(" = null")
                        .append(" where ").append(column)
                    if (resolvedIds.size == 1) {
                        updateContext.append(" = ").bind(resolvedIds[0], fkType)
                    } else {
                        updateContext.append(" in (")
                        resolvedIds.forEachIndexed { index, id ->
                            if (index != 0) updateContext.append(", ")
                            updateContext.bind(id, fkType)
                        }
                        updateContext.append(")")
                    }
                    val updated = runtime.update(con, updateContext.buildCommand())
                    addAffected(affected, AffectedTable.of(childType), updated)
                    count += updated
                } else if (action == org.babyfish.jimmer.sql.DissociateAction.DELETE) {
                    val childRoot = NativeTableCore(null, childType, "tb_1_", false)
                    val childDelete = NativeDeleteImpl<Any>(runtime, childType, NativeNonNullTable(childRoot))
                    val childPredicate = if (resolvedIds.size == 1) {
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            NativeColumnNode<Any>(childRoot, childProp, nativeAssociationColumnName(childProp)),
                            BinaryOperator.EQ,
                            ConstantExpression(resolvedIds[0], fkType)
                        )
                    } else {
                        org.babyfish.jimmer.sql.ast.expr.InPredicate(
                            NativeColumnNode<Any>(childRoot, childProp, nativeAssociationColumnName(childProp)),
                            resolvedIds.map { ConstantExpression(it, fkType) }
                        )
                    }
                    childDelete.where(NativeNonNullKExpression<Boolean>(childPredicate))
                    val childResult = childDelete.executeDeleteResult(con)
                    for ((table, value) in childResult) {
                        addAffected(affected, table, value)
                        count += value
                    }
                }
            }
        }
        if (resolvedIds != null) {
            if (resolvedIds.isEmpty()) return count
            fun deleteByIds(tableType: ImmutableType): Int {
                val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
                context.append("delete from ").append(nativeTableName(tableType))
                    .append(" where ").append(nativeColumnName(idProp))
                if (resolvedIds.size == 1) {
                    context.append(" = ").bind(resolvedIds[0], nativeDbType(idProp))
                } else {
                    context.append(" in (")
                    resolvedIds.forEachIndexed { index, id ->
                        if (index != 0) context.append(", ")
                        context.bind(id, nativeDbType(idProp))
                    }
                    context.append(")")
                }
                val updated = runtime.update(con, context.buildCommand())
                if (updated > 0) {
                    for (id in resolvedIds) {
                        runtime.triggers?.fireEntityEvict(
                            tableType,
                            id,
                            runtime.eventConnection(con),
                            null
                        )
                    }
                }
                return updated
            }
            if (joinedDerived) {
                val rootType = inheritanceInfo!!.rootType
                val derivedDeleted = deleteByIds(type)
                addAffected(affected, AffectedTable.of(type), derivedDeleted)
                count += derivedDeleted
                val rootDeleted = deleteByIds(rootType)
                addAffected(affected, AffectedTable.of(rootType), rootDeleted)
                count += rootDeleted
                return count
            }
            if (joinedRoot) {
                for (derivedType in type.allDerivedTypes) {
                    if (derivedType === type) continue
                    val deletedDerived = deleteByIds(derivedType)
                    addAffected(affected, AffectedTable.of(derivedType), deletedDerived)
                    count += deletedDerived
                }
            }
            val deleted = deleteByIds(type)
            addAffected(affected, AffectedTable.of(type), deleted)
            count += deleted
            return count
        }
        val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
        val mysqlStyle = runtime.dialectName == "mysql" || runtime.dialectName == "mariadb"
        if (mysqlStyle && rootCore.alias.isNotEmpty()) {
            context.append("delete ").append(rootCore.alias).append(" from ")
                .append(nativeTableName(type)).append(" as ").append(rootCore.alias)
        } else {
            context.append("delete from ").append(nativeTableName(type))
            if (rootCore.alias.isNotEmpty()) {
                context.append(" as ").append(rootCore.alias)
            }
        }
        var predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
        for (p in renderedPredicates) {
            val effective = if (mysqlStyle) wrapMySqlTargetSubQueries(p) else p
            predicate = if (predicate == null) effective else predicate.and(effective)
        }
        if (predicate != null) {
            context.append(" where ")
            predicate.render(context)
        }
        val undeleted = runtime.update(con, context.buildCommand())
        addAffected(affected, AffectedTable.of(type), undeleted)
        count += undeleted
        if (undeleted > 0) {
            val direct = evictIds
            if (direct != null) {
                for (id in direct) {
                    runtime.triggers?.fireEntityEvict(
                        type,
                        id,
                        runtime.eventConnection(con),
                        null
                    )
                }
            }
        }
        return count
    }
}

internal class NativeSaveEngine(private val runtime: NativeRuntime) {

    fun <E : Any> save(entity: E, mode: SaveMode, con: SqlConnection?): Pair<Map<AffectedTable, Int>, E> {
        val affected = linkedMapOf<AffectedTable, Int>()
        val visited = ArrayList<Any>()
        val savedModified = ArrayList<Pair<Any, Any?>>()
        val modified: Any? = if (con != null) {
            saveNode(entity, mode, con, emptyMap(), affected, visited, savedModified)
        } else {
            runtime.useConnection(null) { connection ->
                saveNode(entity, mode, connection, emptyMap(), affected, visited, savedModified)
            }
        }
        @Suppress("UNCHECKED_CAST")
        return affected to (modified as? E ?: entity)
    }

    private fun saveNode(
        entity: Any,
        mode: SaveMode,
        con: SqlConnection?,
        forcedReferences: Map<ImmutableProp, Any?>,
        affected: MutableMap<AffectedTable, Int>,
        visited: MutableList<Any>,
        savedModified: MutableList<Pair<Any, Any?>>
    ): Any? {
        val originalEntity = entity
        savedModified.firstOrNull { it.first === originalEntity }?.let { return it.second }
        if (visited.any { it === originalEntity }) return entity
        visited.add(originalEntity)
        var spi = entity as? ImmutableSpi
            ?: throw IllegalArgumentException("Entity must be an immutable object")
        var type = spi.__type()
        var idProp = type.idProp
        val intercepted = applyDraftInterceptors(
            runtime,
            spi,
            if (spi.__isLoaded(idProp.id) && mode != SaveMode.INSERT_ONLY) spi else null
        )
        if (intercepted !== spi) {
            spi = intercepted as ImmutableSpi
            type = spi.__type()
            idProp = type.idProp
        }
        var idLoaded = spi.__isLoaded(idProp.id)
        var idValue = if (idLoaded) spi.__get(idProp.id) else null
        var matchedExisting = false
        if (!idLoaded &&
            mode != SaveMode.INSERT_ONLY &&
            mode != SaveMode.NON_IDEMPOTENT_UPSERT &&
            type.keyProps.isNotEmpty() &&
            type.keyProps.all { spi.__isLoaded(it.id) }
        ) {
            val existing = findExistingIdByKeys(con, type, spi, type.keyProps)
            if (existing != null) {
                idValue = existing
                idLoaded = true
                matchedExisting = true
            }
        }
        if (!idLoaded && !matchedExisting && mode != SaveMode.UPDATE_ONLY) {
            val platformType = org.babyfish.jimmer.compat.platformClassOf(type.kotlinClass)
            val generator = runtime.configuration.idGeneratorMap[platformType]
                ?: runtime.configuration.idGeneratorMap[null]
            if (generator is org.babyfish.jimmer.sql.meta.UserIdGenerator<*>) {
                val generated = generator.generate(platformType)
                if (generated != null) {
                    spi = Internal.produce(
                        type,
                        spi,
                        true,
                        DraftConsumer<Any> { draft ->
                            (draft as DraftSpi).__set(idProp.id, generated)
                        }
                    ) as ImmutableSpi
                    idLoaded = true
                    idValue = generated
                }
            }
        }

        val referenceResults = mutableMapOf<ImmutableProp, Any?>()
        val referenceProps = type.props.values.filter {
            it.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE &&
                spi.__isLoaded(it.id)
        }
        for (prop in referenceProps) {
            val raw = spi.__get(prop.id)
            val target = raw as? ImmutableSpi ?: continue
            val loadedScalars = target.__type().props.values.any { other ->
                other !== target.__type().idProp &&
                    other.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR &&
                    target.__isLoaded(other.id)
            }
            val loadedAssociations = target.__type().props.values.any { other ->
                other.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST &&
                    target.__isLoaded(other.id)
            }
            if (loadedScalars || loadedAssociations) {
                referenceResults[prop] = saveNode(
                    target, SaveMode.UPSERT, con, emptyMap(), affected, visited, savedModified
                )
            }
        }

        val listProps = type.props.values.filter {
            it.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST &&
                spi.__isLoaded(it.id)
        }

        val versionProp = type.versionProp
        val logicalProp = type.logicalDeletedProp
        fun logicalInitial(): Any? = when (logicalProp?.elementClass?.simpleName) {
            "Long" -> 0L
            "Int" -> 0
            "Boolean" -> false
            "Short" -> 0.toShort()
            else -> logicalProp?.enumValues?.firstOrNull()
        }
        val scalarProps = type.props.values.filter { prop ->
            !prop.isFormula &&
                !prop.isTransient &&
                !isNativeIdViewProp(prop) &&
                (prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR ||
                    prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR_LIST ||
                    prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) &&
                (spi.__isLoaded(prop.id) || forcedReferences.containsKey(prop) ||
                    (prop === versionProp && mode != SaveMode.UPDATE_ONLY) ||
                    (prop === logicalProp && mode != SaveMode.UPDATE_ONLY))
        }
        fun rawValue(prop: ImmutableProp): Any? =
            if (forcedReferences.containsKey(prop)) forcedReferences[prop]
            else if (spi.__isLoaded(prop.id)) spi.__get(prop.id)
            else if (prop === versionProp) 0
            else if (prop === logicalProp) logicalInitial()
            else null
        fun dbValue(prop: ImmutableProp, raw: Any?): Any? {
            if (raw == null) return null
            if (prop.isSerialized) return encodeNativeSerialized(raw)
            if (prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) {
                if (raw is ImmutableSpi) {
                    val targetIdProp = prop.targetType.idProp
                    return if (raw.__isLoaded(targetIdProp.id)) raw.__get(targetIdProp.id) else null
                }
                return raw
            }
            return when (raw) {
                is Enum<*> -> prop.enumSqlNames?.getOrNull(raw.ordinal) ?: raw.name
                is List<*> -> raw.joinToString(",")
                else -> raw
            }
        }
        fun column(prop: ImmutableProp): String =
            if (prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) {
                nativeAssociationColumnName(prop)
            } else nativeColumnName(prop)

        data class SaveField(val prop: ImmutableProp, val column: String, val raw: Any?)

        fun embeddedLoadedValue(root: Any?, path: List<ImmutableProp>): Pair<Boolean, Any?> {
            var current: Any? = root
            for (embeddedProp in path) {
                if (current == null) {
                    return true to null
                }
                if (current !is ImmutableSpi || !current.__isLoaded(embeddedProp.id)) {
                    return false to null
                }
                current = current.__get(embeddedProp.id)
            }
            return true to current
        }

        val saveFields = ArrayList<SaveField>()
        for (prop in scalarProps) {
            if (prop.isNativeEmbedded()) {
                val raw = rawValue(prop)
                val leaves = nativeEmbeddedLeaves(listOf(prop))
                if (raw == null) {
                    for (leaf in leaves) {
                        saveFields.add(SaveField(leaf.leaf, leaf.column, null))
                    }
                } else {
                    for (leaf in leaves) {
                        val relativePath = leaf.path.drop(1)
                        val (loaded, value) = embeddedLoadedValue(raw, relativePath)
                        if (loaded) {
                            saveFields.add(SaveField(leaf.leaf, leaf.column, value))
                        }
                    }
                }
            } else {
                saveFields.add(SaveField(prop, column(prop), rawValue(prop)))
            }
        }

        val inheritanceInfo = type.inheritanceInfo
        val discriminatorProp = inheritanceInfo?.discriminatorProp?.let { p ->
            type.props[p.name] ?: p
        }
        val discriminatorValue = type.discriminatorValue
        val syntheticDiscriminator = if (inheritanceInfo != null &&
            discriminatorProp != null &&
            discriminatorValue != null &&
            !spi.__isLoaded(discriminatorProp.id) &&
            saveFields.none { it.prop === discriminatorProp || it.prop.name == discriminatorProp.name }
        ) {
            SaveField(discriminatorProp, column(discriminatorProp), discriminatorValue)
        } else {
            null
        }
        val insertFields = if (syntheticDiscriminator != null) saveFields + syntheticDiscriminator else saveFields
        val joinedDerived = inheritanceInfo != null &&
            inheritanceInfo.strategy == org.babyfish.jimmer.sql.InheritanceType.JOINED &&
            inheritanceInfo.rootType !== type
        val rootType = inheritanceInfo?.rootType
        val rootPropNames = rootType?.props?.keys ?: emptySet()
        fun belongsToRoot(field: SaveField): Boolean =
            rootType != null && (rootPropNames.contains(field.prop.name) ||
                field.prop.name == discriminatorProp?.name)
        var joinedHandled = false

        val updateOnly = mode == SaveMode.UPDATE_ONLY || matchedExisting
        val count: Int
        if (updateOnly) {
            if (!idLoaded) throw IllegalArgumentException("UPDATE_ONLY requires an id-loaded entity")
            val updateFields = saveFields.filter {
                it.prop !== idProp &&
                    (!matchedExisting || (it.prop !== versionProp && !(it.prop === logicalProp && !spi.__isLoaded(it.prop.id))))
            }
            if (updateFields.isEmpty()) {
                count = 0
            } else if (joinedDerived && rootType != null) {
                val rootFields = updateFields.filter(::belongsToRoot)
                val derivedFields = updateFields.filterNot(::belongsToRoot)
                fun updateJoined(tableType: ImmutableType, fields: List<SaveField>): Int {
                    if (fields.isEmpty()) return 0
                    val builder = UpdateBuilder(nativeTableName(tableType), runtime.dialectName)
                    for (field in fields) {
                        val prop = field.prop
                        val raw = field.raw
                        val value = if (prop === versionProp && !spi.__isLoaded(prop.id)) {
                            null
                        } else if (prop === versionProp) {
                            val old = (raw as? Number)?.toInt() ?: 0
                            old + 1
                        } else {
                            dbValue(prop, raw)
                        }
                        if (prop === versionProp && value == null) {
                            val table = NativeTableCore(null, tableType, "", false)
                            val columnExpr = NativeColumnNode<Any>(table, prop, nativeColumnName(prop))
                            builder.set(
                                field.column,
                                BinaryExpression<Any>(
                                    columnExpr,
                                    BinaryOperator.PLUS,
                                    ConstantExpression(1, DbType.INT),
                                    DbType.INT
                                )
                            )
                        } else {
                            builder.set(field.column, ConstantExpression(value, nativeDbType(prop)))
                        }
                    }
                    val idColumn = nativeColumnName(idProp)
                    builder.where(
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>(
                                idColumn,
                                nativeDbType(idProp)
                            ),
                            org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                            ConstantExpression(idValue, nativeDbType(idProp))
                        )
                    )
                    if (fields.any { it.prop === versionProp } &&
                        versionProp != null &&
                        spi.__isLoaded(versionProp.id)
                    ) {
                        builder.where(
                            org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                                org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>(
                                    nativeColumnName(versionProp),
                                    nativeDbType(versionProp)
                                ),
                                org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                                ConstantExpression(rawValue(versionProp), nativeDbType(versionProp))
                            )
                        )
                    }
                    return runtime.update(con, builder.build())
                }
                val rootCount = updateJoined(rootType, rootFields)
                val derivedCount = updateJoined(type, derivedFields)
                addAffected(affected, AffectedTable.of(rootType), rootCount)
                addAffected(affected, AffectedTable.of(type), derivedCount)
                joinedHandled = true
                count = rootCount + derivedCount
            } else {
                val builder = UpdateBuilder(nativeTableName(type), runtime.dialectName)
                for (field in updateFields) {
                    val prop = field.prop
                    val raw = field.raw
                    val value = if (prop === versionProp && !spi.__isLoaded(prop.id)) {
                        null
                    } else if (prop === versionProp) {
                        val old = (raw as? Number)?.toInt() ?: 0
                        old + 1
                    } else {
                        dbValue(prop, raw)
                    }
                    if (prop === versionProp && value == null) {
                        val table = NativeTableCore(null, type, "", false)
                        val columnExpr = NativeColumnNode<Any>(
                            table,
                            prop,
                            nativeColumnName(prop)
                        )
                        builder.set(field.column, BinaryExpression<Any>(columnExpr, BinaryOperator.PLUS, ConstantExpression(1, DbType.INT), DbType.INT))
                    } else {
                        builder.set(field.column, ConstantExpression(value, nativeDbType(prop)))
                    }
                }
                if (idProp != null) {
                    builder.where(
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>(
                                nativeColumnName(idProp),
                                nativeDbType(idProp)
                            ),
                            org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                            ConstantExpression(idValue, nativeDbType(idProp))
                        )
                    )
                }
                if (versionProp != null && spi.__isLoaded(versionProp.id)) {
                    builder.where(
                        org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                            org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>(
                                nativeColumnName(versionProp),
                                nativeDbType(versionProp)
                            ),
                            org.babyfish.jimmer.sql.ast.expr.BinaryOperator.EQ,
                            ConstantExpression(rawValue(versionProp), nativeDbType(versionProp))
                        )
                    )
                }
                count = runtime.update(con, builder.build())
            }
        } else if (joinedDerived && rootType != null &&
            (mode == SaveMode.INSERT_ONLY || mode == SaveMode.NON_IDEMPOTENT_UPSERT || !idLoaded)
        ) {
            val rootFields = insertFields.filter(::belongsToRoot)
            val derivedFields = insertFields.filterNot(::belongsToRoot)
            val rootCols = rootFields.map { it.column }
            val rootValues = rootFields.map {
                ConstantExpression(dbValue(it.prop, it.raw), nativeDbType(it.prop))
            }
            val rootBuilder = InsertBuilder(nativeTableName(rootType), rootCols, rootValues, runtime.dialectName)
            var rootCount: Int
            if (!idLoaded && runtime.dialectName != "sqlite" && runtime.usesDefaultExecutor) {
                val keyColumn = if (idProp != null) nativeColumnName(idProp) else null
                val inserted = runtime.updateWithGeneratedKey(con, rootBuilder.build(), keyColumn)
                rootCount = inserted.first
                if (inserted.second != null) {
                    idValue = convertNativeValue(inserted.second, idProp.elementClass)
                    idLoaded = idValue != null
                }
            } else {
                rootCount = runtime.update(con, rootBuilder.build())
                if (!idLoaded && runtime.dialectName == "sqlite") {
                    val generated = queryGeneratedId(con, rootType)
                    if (generated != null) {
                        idValue = generated
                        idLoaded = true
                    }
                }
            }
            if (!idLoaded || idValue == null) {
                throw IllegalStateException("Cannot obtain id for ${type.kotlinClass}")
            }
            val derivedCols = ArrayList<String>(derivedFields.size + 1)
            val derivedValues = ArrayList<ExpressionNode<*>>(derivedFields.size + 1)
            derivedCols.add(nativeColumnName(idProp))
            derivedValues.add(ConstantExpression(idValue, nativeDbType(idProp)))
            for (field in derivedFields) {
                derivedCols.add(field.column)
                derivedValues.add(ConstantExpression(dbValue(field.prop, field.raw), nativeDbType(field.prop)))
            }
            val derivedBuilder = InsertBuilder(
                nativeTableName(type),
                derivedCols,
                derivedValues,
                runtime.dialectName
            )
            val derivedCount = runtime.update(con, derivedBuilder.build())
            addAffected(affected, AffectedTable.of(rootType), rootCount)
            addAffected(affected, AffectedTable.of(type), derivedCount)
            joinedHandled = true
            count = rootCount + derivedCount
        } else if (mode == SaveMode.INSERT_ONLY || mode == SaveMode.NON_IDEMPOTENT_UPSERT || !idLoaded) {
            val cols = insertFields.map { it.column }
            val values = insertFields.map { ConstantExpression(dbValue(it.prop, it.raw), nativeDbType(it.prop)) }
            val builder = InsertBuilder(nativeTableName(type), cols, values, runtime.dialectName)
            if (!idLoaded && runtime.dialectName != "sqlite" && runtime.usesDefaultExecutor) {
                val keyColumn = if (idProp != null) nativeColumnName(idProp) else null
                val inserted = runtime.updateWithGeneratedKey(con, builder.build(), keyColumn)
                count = inserted.first
                if (inserted.second != null) {
                    idValue = convertNativeValue(inserted.second, idProp.elementClass)
                    idLoaded = idValue != null
                }
            } else {
                count = runtime.update(con, builder.build())
                if (!idLoaded && runtime.dialectName == "sqlite") {
                    val generated = queryGeneratedId(con, type)
                    if (generated != null) {
                        idValue = generated
                        idLoaded = true
                    }
                }
            }
        } else if (idLoaded && mode == SaveMode.UPSERT && insertFields.none { it.prop !== idProp }) {
            val builder = UpdateBuilder(nativeTableName(type), runtime.dialectName)
            builder.set(
                column(idProp),
                ConstantExpression(dbValue(idProp, rawValue(idProp)), nativeDbType(idProp))
            )
            builder.where(
                org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                    org.babyfish.jimmer.sql.ast.expr.ColumnExpression<Any>(
                        column(idProp),
                        nativeDbType(idProp)
                    ),
                    BinaryOperator.EQ,
                    ConstantExpression(idValue, nativeDbType(idProp))
                )
            )
            count = runtime.update(con, builder.build())
        } else {
            val cols = insertFields.map { it.column }
            val values = insertFields.map { ConstantExpression(dbValue(it.prop, it.raw), nativeDbType(it.prop)) }
            val updates = if (mode == SaveMode.INSERT_IF_ABSENT) {
                emptyList()
            } else {
                saveFields.filter {
                    it.prop !== idProp &&
                        it.prop !== versionProp &&
                        !(it.prop === logicalProp && !spi.__isLoaded(it.prop.id))
                }.map {
                    it.column to ConstantExpression<Any?>(dbValue(it.prop, it.raw), nativeDbType(it.prop))
                }
            }
            val builder = UpsertBuilder(
                nativeTableName(type),
                listOf(column(idProp)),
                cols,
                values,
                updates,
                runtime.dialectName
            )
            count = runtime.update(con, builder.build())
        }
        if (!joinedHandled) {
            addAffected(affected, AffectedTable.of(type), count)
        }

        val modifiedLists = mutableMapOf<ImmutableProp, List<Any?>>()
        if (idLoaded && idValue != null) {
            for (prop in listProps) {
                val items = (spi.__get(prop.id) as? List<*>) ?: continue
                val modifiedItems = ArrayList<Any?>(items.size)
                val isMiddle = prop.middleTableName != null || prop.mappedBy?.middleTableName != null
                if (isMiddle) {
                    for (item in items) {
                        val target = item as? ImmutableSpi ?: run {
                            modifiedItems.add(item)
                            continue
                        }
                        val targetType = target.__type()
                        val hasData = targetType.props.values.any { other ->
                            other !== targetType.idProp &&
                                (other.category == org.babyfish.jimmer.meta.ImmutablePropCategory.SCALAR ||
                                    other.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) &&
                                target.__isLoaded(other.id)
                        }
                        modifiedItems.add(
                            if (hasData) {
                                saveNode(
                                    target, SaveMode.UPSERT, con, emptyMap(), affected, visited, savedModified
                                )
                            } else {
                                target
                            }
                        )
                    }
                    val metadata = NativeAssociationMetadata.of(prop)
                    val targetIds = items.mapNotNull { item ->
                        val target = item as? ImmutableSpi ?: return@mapNotNull null
                        val targetIdProp = target.__type().idProp
                        if (target.__isLoaded(targetIdProp.id)) target.__get(targetIdProp.id) else null
                    }.distinct()
                    val mappingCount = saveManyToMany(con, metadata, prop, idValue, targetIds)
                    if (mappingCount != 0) {
                        addAffected(affected, AffectedTable.of(prop), mappingCount)
                        val inverse = prop.mappedBy
                        if (inverse != null) {
                            addAffected(affected, AffectedTable.of(inverse), mappingCount)
                        }
                    }
                } else {
                    val backProp = prop.mappedBy
                    val forced = if (backProp != null) mapOf(backProp to idValue) else emptyMap()
                    for (item in items) {
                        val target = item as? ImmutableSpi ?: run {
                            modifiedItems.add(item)
                            continue
                        }
                        modifiedItems.add(
                            saveNode(
                                target,
                                if (mode == SaveMode.UPDATE_ONLY) SaveMode.UPSERT else mode,
                                con,
                                forced,
                                affected,
                                visited,
                                savedModified
                            )
                        )
                    }
                    if (backProp != null) {
                        val retainedIds = modifiedItems.mapNotNull { child ->
                            val childSpi = child as? ImmutableSpi ?: return@mapNotNull null
                            val childIdProp = childSpi.__type().idProp
                            if (childSpi.__isLoaded(childIdProp.id)) childSpi.__get(childIdProp.id) else null
                        }.toSet()
                        cleanupOrphans(con, prop.targetType, backProp, idValue!!, retainedIds, affected)
                    }
                }
                modifiedLists[prop] = modifiedItems
            }
        }
        val modified = buildModifiedEntity(
            spi,
            type,
            idLoaded,
            idValue,
            forcedReferences,
            referenceResults,
            modifiedLists
        )
        if (count > 0) {
            runtime.triggers?.fireEntityTableChange(
                null,
                modified ?: spi,
                runtime.eventConnection(con),
                null
            )
        }
        savedModified.add(originalEntity to modified)
        return modified
    }

    private fun applyDraftInterceptors(
        runtime: NativeRuntime,
        spi: ImmutableSpi,
        original: ImmutableSpi?
    ): Any {
        val interceptors = runtime.configuration.draftInterceptors
        if (interceptors.isEmpty()) return spi
        val ctx = org.babyfish.jimmer.runtime.DraftContext(null)
        try {
            val draft = ctx.toDraftObject<DraftSpi>(spi)
            for (interceptor in interceptors) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    val typed = interceptor as org.babyfish.jimmer.sql.DraftInterceptor<Any, org.babyfish.jimmer.Draft>
                    typed.beforeSave(draft, original)
                } catch (_: ClassCastException) {
                    // Interceptor targets a different entity type.
                }
            }
            return ctx.resolveObject<Any>(draft) ?: spi
        } finally {
            ctx.dispose()
        }
    }

    private fun buildModifiedEntity(
        spi: ImmutableSpi,
        type: ImmutableType,
        idLoaded: Boolean,
        idValue: Any?,
        forcedReferences: Map<ImmutableProp, Any?>,
        referenceResults: Map<ImmutableProp, Any?>,
        modifiedLists: Map<ImmutableProp, List<Any?>>
    ): Any? {
        val isIdView = mutableMapOf<ImmutableProp, Boolean>()
        for (prop in type.props.values) {
            if (prop !== type.idProp && prop.name.endsWith("Id")) {
                val baseName = prop.name.removeSuffix("Id")
                isIdView[prop] = type.props.values.any {
                    it.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE &&
                        it.name == baseName
                }
            }
        }
        return Internal.produce(
            type,
            null,
            true,
            DraftConsumer<Any> { draft ->
                val target = draft as DraftSpi
                for (prop in type.props.values) {
                    when (prop.category) {
                        org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE_LIST -> {
                            if (spi.__isLoaded(prop.id)) {
                                target.__set(prop.id, modifiedLists[prop] ?: spi.__get(prop.id))
                            }
                        }
                        org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE -> {
                            val value: Any? = when {
                                forcedReferences.containsKey(prop) -> {
                                    val raw = forcedReferences[prop]
                                    if (raw is ImmutableSpi) raw
                                    else if (raw != null) {
                                        org.babyfish.jimmer.ImmutableObjects.makeIdOnly<Any>(prop.targetType, raw)
                                    } else {
                                        null
                                    }
                                }
                                referenceResults.containsKey(prop) -> referenceResults[prop]
                                spi.__isLoaded(prop.id) -> spi.__get(prop.id)
                                else -> continue
                            }
                            target.__set(prop.id, value)
                        }
                        else -> {
                            if (isIdView[prop] == true) continue
                            if (spi.__isLoaded(prop.id)) {
                                target.__set(prop.id, spi.__get(prop.id))
                            } else if (prop === type.idProp && idLoaded && idValue != null) {
                                target.__set(prop.id, idValue)
                            } else if (prop === type.logicalDeletedProp) {
                                target.__set(prop.id, nativeLogicalDeletedInitial(prop))
                            }
                        }
                    }
                }
            }
        )
    }

    private fun findExistingIdByKeys(
        con: SqlConnection?,
        type: ImmutableType,
        spi: ImmutableSpi,
        keyProps: List<ImmutableProp>
    ): Any? {
        val idProp = type.idProp
        val root = NativeTableCore(null, type, "tb_1_", false)
        val columns = listOf(
            NativeSelectColumn(
                NativeColumnNode<Any>(root, idProp, nativeColumnName(idProp)),
                idProp
            )
        )
        val builder = SelectQueryBuilder(columns.map { it.node }, runtime.dialectName)
        builder.from(nativeTableName(type), "tb_1_")
        var predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode? = null
        fun add(p: org.babyfish.jimmer.sql.ast.expr.PredicateNode) {
            predicate = if (predicate == null) p else predicate!!.and(p)
        }
        for (prop in keyProps) {
            val raw = spi.__get(prop.id)
            val columnName: String
            val value: Any?
            if (prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE) {
                columnName = nativeAssociationColumnName(prop)
                val target = raw as? ImmutableSpi
                val targetIdProp = prop.targetType.idProp
                value = if (target != null && target.__isLoaded(targetIdProp.id)) {
                    target.__get(targetIdProp.id)
                } else {
                    null
                }
            } else {
                columnName = nativeColumnName(prop)
                value = when (raw) {
                    is Enum<*> -> prop.enumSqlNames?.getOrNull(raw.ordinal) ?: raw.name
                    else -> raw
                }
            }
            val node = NativeColumnNode<Any>(root, prop, columnName)
            if (value == null) {
                add(org.babyfish.jimmer.sql.ast.expr.NullCheckPredicate(node, false))
            } else {
                add(
                    org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                        node,
                        BinaryOperator.EQ,
                        ConstantExpression(value, nativeDbType(prop))
                    )
                )
            }
        }
        type.logicalDeletedProp?.let { add(nativeLogicalDeletedPredicate(root, it)) }
        builder.where(predicate)
        return runtime.queryRows(con, builder.build(), columns).firstOrNull()?.getOrNull(0)
    }

    private fun cleanupOrphans(
        con: SqlConnection?,
        childType: ImmutableType,
        backProp: ImmutableProp,
        parentId: Any,
        retainedIds: Set<Any>,
        affected: MutableMap<AffectedTable, Int>
    ) {
        val idProp = childType.idProp
        val root = NativeTableCore(null, childType, "tb_1_", false)
        val columns = listOf(
            NativeSelectColumn(
                NativeColumnNode<Any>(root, idProp, nativeColumnName(idProp)),
                idProp
            )
        )
        val builder = SelectQueryBuilder(columns.map { it.node }, runtime.dialectName)
        builder.from(nativeTableName(childType), "tb_1_")
        var predicate: org.babyfish.jimmer.sql.ast.expr.PredicateNode =
            org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate(
                NativeColumnNode<Any>(root, backProp, nativeAssociationColumnName(backProp)),
                BinaryOperator.EQ,
                ConstantExpression(parentId, nativeDbType(backProp))
            )
        val logicalProp = childType.logicalDeletedProp
        if (logicalProp != null) {
            predicate = predicate.and(nativeLogicalDeletedPredicate(root, logicalProp))
        }
        builder.where(predicate)
        val existingIds = runtime.queryRows(con, builder.build(), columns).mapNotNull { it.getOrNull(0) }
        for (childId in existingIds) {
            if (childId in retainedIds) continue
            val context = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
            if (logicalProp != null) {
                context.append("update ").append(nativeTableName(childType))
                    .append(" set ").append(nativeColumnName(logicalProp)).append(" = ")
                context.bind(nativeLogicalDeletedValue(logicalProp), nativeDbType(logicalProp))
                context.append(" where ").append(nativeColumnName(idProp)).append(" = ")
                context.bind(childId, nativeDbType(idProp))
            } else {
                context.append("delete from ").append(nativeTableName(childType))
                    .append(" where ").append(nativeColumnName(idProp)).append(" = ")
                context.bind(childId, nativeDbType(idProp))
            }
            val count = runtime.update(con, context.buildCommand())
            addAffected(affected, AffectedTable.of(childType), count)
        }
    }

    private fun queryGeneratedId(con: SqlConnection?, type: ImmutableType): Any? {
        if (runtime.dialectName != "sqlite") return null
        val command = org.babyfish.jimmer.sql.db.SqlCommand("select last_insert_rowid()")
        val row = runtime.queryOneRow(con, command, emptyList()) ?: return null
        val raw = row.firstOrNull() ?: return null
        val idProp = type.idProp
        return convertNativeValue(raw, idProp.elementClass)
    }

    private fun saveManyToMany(
        con: SqlConnection?,
        metadata: NativeAssociationMetadata,
        prop: ImmutableProp,
        sourceId: Any,
        targetIds: List<Any>
    ): Int {
        var count = 0
        val deleteContext = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
        deleteContext.append("delete from ").append(metadata.middleTable)
            .append(" where ").append(metadata.sourceColumn).append(" = ")
        deleteContext.bind(sourceId)
        if (targetIds.isNotEmpty()) {
            deleteContext.append(" and ").append(metadata.targetColumn).append(" not in (")
            targetIds.forEachIndexed { index, id ->
                if (index != 0) deleteContext.append(", ")
                deleteContext.bind(id)
            }
            deleteContext.append(")")
        }
        count += runtime.update(con, deleteContext.buildCommand())
        val mysqlStyle = runtime.dialectName == "mysql" || runtime.dialectName == "mariadb"
        for (targetId in targetIds) {
            val insertContext = org.babyfish.jimmer.sql.db.SqlRenderContext(runtime.dialectName)
            insertContext.append(if (mysqlStyle) "insert ignore into " else "insert into ")
                .append(metadata.middleTable)
                .append(" (").append(metadata.sourceColumn).append(", ").append(metadata.targetColumn)
                .append(") values (")
            insertContext.bind(sourceId)
            insertContext.append(", ")
            insertContext.bind(targetId)
            insertContext.append(")")
            if (!mysqlStyle) {
                insertContext.append(" on conflict(")
                    .append(metadata.sourceColumn).append(", ").append(metadata.targetColumn)
                    .append(") do nothing")
            }
            val inserted = runtime.update(con, insertContext.buildCommand())
            count += inserted
            if (inserted > 0) {
                runtime.triggers?.fireMiddleTableInsert(
                    prop,
                    sourceId,
                    targetId,
                    runtime.eventConnection(con),
                    null
                )
            }
        }
        return count
    }

    private fun addAffected(map: MutableMap<AffectedTable, Int>, key: AffectedTable, count: Int) {
        if (count != 0) {
            map[key] = (map[key] ?: 0) + count
        }
    }

    private fun entityId(spi: ImmutableSpi): Any? {
        val idProp = spi.__type().idProp
        return if (spi.__isLoaded(idProp.id)) spi.__get(idProp.id) else null
    }
}

internal class NativeSaveCommandImpl<E : Any>(
    private val client: NativeKSqlClientImpl,
    private val entity: E,
    private val defaultConnection: SqlConnection? = null
) : KSimpleEntitySaveCommand<E>, KSaveCommandDsl {
    private var mode: SaveMode = SaveMode.UPSERT
    private var associatedMode = org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode.MERGE
    private var versionMode = org.babyfish.jimmer.sql.ast.mutation.VersionMode.OPTIMISTIC_LOCK

    override fun setMode(mode: SaveMode) { this.mode = mode }
    override fun setAssociatedModeAll(mode: org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode) { associatedMode = mode }
    override fun setVersionMode(mode: org.babyfish.jimmer.sql.ast.mutation.VersionMode) { versionMode = mode }

    private fun executeInternal(con: SqlConnection?, fetcher: Fetcher<E>?): KSimpleSaveResult<E> {
        val (affected, saved) = client.saveEngine.save(entity, mode, con ?: defaultConnection)
        return KSimpleSaveResultImpl(SimpleSaveResult(affected, entity, saved))
    }

    override fun execute(): KSimpleSaveResult<E> = executeInternal(null, null)
    override fun execute(fetcher: Fetcher<E>?): KSimpleSaveResult<E> = executeInternal(null, fetcher)
    override fun <V : View<E>> execute(viewType: KClass<V>): KSimpleSaveResult.View<E, V> =
        executeWithView(null, viewType)

    override fun execute(con: SqlConnection?): KSimpleSaveResult<E> = executeInternal(con, null)
    override fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): KSimpleSaveResult<E> = executeInternal(con, fetcher)
    override fun <V : View<E>> execute(con: SqlConnection?, viewType: KClass<V>): KSimpleSaveResult.View<E, V> =
        executeWithView(con, viewType)

    private fun <V : View<E>> executeWithView(con: SqlConnection?, viewType: KClass<V>): KSimpleSaveResult.View<E, V> {
        val base = executeInternal(con, null) as KSimpleSaveResultImpl<E>
        @Suppress("UNCHECKED_CAST")
        val metadata = DtoMetadata.of<E, V>(viewType)
        val java = SimpleSaveResult.View(
            base.affectedRowCountMap, base.originalEntity, base.modifiedEntity,
            base.isAccepted, metadata.converter.apply(base.modifiedEntity)
        )
        return KSimpleSaveResultImpl.ViewImpl(java)
    }
}

internal class NativeBatchSaveCommandImpl<E : Any>(
    private val client: NativeKSqlClientImpl,
    private val entities: Iterable<E>,
    private val defaultConnection: SqlConnection? = null
) : KBatchEntitySaveCommand<E>, KSaveCommandDsl {
    private var mode: SaveMode = SaveMode.UPSERT
    private var versionMode = org.babyfish.jimmer.sql.ast.mutation.VersionMode.OPTIMISTIC_LOCK
    private var associatedMode = org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode.MERGE

    override fun setMode(mode: SaveMode) { this.mode = mode }
    override fun setAssociatedModeAll(mode: org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode) { associatedMode = mode }
    override fun setVersionMode(mode: org.babyfish.jimmer.sql.ast.mutation.VersionMode) { versionMode = mode }

    private fun executeInternal(con: SqlConnection?): KBatchSaveResult<E> {
        var total = 0
        val items = mutableListOf<BatchSaveResult.Item<E>>()
        val affectedTotal = linkedMapOf<AffectedTable, Int>()
        for (entity in entities) {
            val (affected, saved) = client.saveEngine.save(entity, mode, con ?: defaultConnection)
            total += affected.values.sum()
            for ((table, count) in affected) {
                affectedTotal[table] = (affectedTotal[table] ?: 0) + count
            }
            items.add(BatchSaveResult.Item(entity, saved))
        }
        return KBatchSaveResultImpl(BatchSaveResult(affectedTotal, items))
    }

    override fun execute(): KBatchSaveResult<E> = executeInternal(null)
    override fun execute(fetcher: Fetcher<E>?): KBatchSaveResult<E> = executeInternal(null)
    override fun execute(con: SqlConnection?): KBatchSaveResult<E> = executeInternal(con)
    override fun execute(con: SqlConnection?, fetcher: Fetcher<E>?): KBatchSaveResult<E> = executeInternal(con)

    override fun <V : View<E>> execute(viewType: KClass<V>): KBatchSaveResult.View<E, V> =
        executeWithView(null, viewType)

    override fun <V : View<E>> execute(con: SqlConnection?, viewType: KClass<V>): KBatchSaveResult.View<E, V> =
        executeWithView(con, viewType)

    private fun <V : View<E>> executeWithView(con: SqlConnection?, viewType: KClass<V>): KBatchSaveResult.View<E, V> {
        @Suppress("UNCHECKED_CAST")
        val base = executeInternal(con) as KBatchSaveResultImpl<E>
        @Suppress("UNCHECKED_CAST")
        val metadata = DtoMetadata.of<E, V>(viewType)
        @Suppress("UNCHECKED_CAST")
        val java = org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
            .View<E, V>(base.affectedRowCountMap, base.items.map {
                BatchSaveResult.View.ViewItem(
                    it.originalEntity, it.modifiedEntity, it.isAccepted,
                    metadata.converter.apply(it.modifiedEntity)
                )
            })
        return KBatchSaveResultImpl.ViewImpl(java)
    }
}
