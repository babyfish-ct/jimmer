package org.babyfish.jimmer.sql.kt.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.compat.PlatformStream
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.kt.ast.KExecutable
import org.babyfish.jimmer.sql.kt.ast.KSelectionExecutable
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.ast.mutation.*
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTableEx
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike
import org.babyfish.jimmer.sql.runtime.SqlConnection
import org.babyfish.jimmer.sql.runtime.TupleMapper

internal fun extractPropColumn(expr: KPropExpression<*>): Pair<ImmutableProp, String> {
    val node = when (val n = expr.nativeNode) {
        is NativeColumnNode<*> -> n
        else -> throw IllegalArgumentException("Expression is not a property expression: $expr")
    }
    val prop = node.prop ?: throw IllegalArgumentException("Property expression has no property: $expr")
    return prop to node.column
}

internal fun appendSqlJoin(context: SqlRenderContext, join: NativeJoin) {
    context.append(if (join.outer) " left join " else " inner join ")
    context.append(nativeTableName(join.target.immutableType)).append(" ").append(join.target.alias)
    if (join.condition != null) {
        context.append(" on ")
        join.condition.render(context)
    }
}

internal fun appendSqlPredicates(context: SqlRenderContext, predicates: List<PredicateNode>) {
    if (predicates.isEmpty()) return
    context.append(" where ")
    if (predicates.size == 1) {
        predicates[0].render(context)
    } else {
        predicates.forEachIndexed { i, p ->
            if (i != 0) context.append(" and ")
            org.babyfish.jimmer.sql.ast.expr.renderPredicateChild(context, p, 6)
        }
    }
}

internal fun appendSqlSourceQuery(
    context: SqlRenderContext,
    state: NativeQueryState,
    sourceAlias: String = state.rootTable.alias,
    includeOrder: Boolean = true,
    ensureWhereClause: Boolean = false
) {
    if (!state.rootless) {
        context.append(" from ").append(nativeTableName(state.rootTable.immutableType))
            .append(" ").append(sourceAlias)
        for (join in state.scope.joins) appendSqlJoin(context, join)
    }
    appendSqlPredicates(context, state.predicates)
    if (ensureWhereClause && state.predicates.isEmpty()) {
        context.append(" where 1=1")
    }
    if (state.groupBys.isNotEmpty()) {
        context.append(" group by ")
        state.groupBys.forEachIndexed { i, n ->
            if (i != 0) context.append(", ")
            n.render(context)
        }
    }
    if (state.having.isNotEmpty()) {
        context.append(" having ")
        state.having.forEachIndexed { i, p ->
            if (i != 0) context.append(" and ")
            p.render(context)
        }
    }
    if (includeOrder && state.orders.isNotEmpty()) {
        context.append(" order by ")
        state.orders.forEachIndexed { i, o ->
            if (i != 0) context.append(", ")
            o.expression.render(context)
            context.append(if (o.descending) " desc" else " asc")
            if (o.nullsFirst == true) context.append(" nulls first")
            if (o.nullsFirst == false) context.append(" nulls last")
        }
    }
}

private class ExcludedColumnNode(
    private val column: String
) : ExpressionNode<Any?> {
    override fun render(context: SqlRenderContext) {
        val dialect = context.dialectName
        if (dialect == "mysql" || dialect == "mariadb") {
            context.append("values(").append(column).append(")")
        } else {
            context.append("excluded.").append(column)
        }
    }
}

internal open class NativeInsertCommand<E : Any, B : KPropsLike>(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    override val sourceTable: B,
    override val table: KNonNullTableEx<E>
) : KMutableInsert<E, B> {
    private val assignments = mutableListOf<Triple<ImmutableProp, String, ExpressionNode<*>>>()
    private var conflictDoNothing = false
    private val conflictProps = mutableListOf<Pair<ImmutableProp, String>>()

    override fun <T : Any> set(target: KPropExpression<T>, source: KExpression<out T>) {
        val (prop, column) = extractPropColumn(target)
        assignments.add(Triple(prop, column, source.nativeNode))
    }

    override fun onConflictDoNothing() {
        conflictDoNothing = true
    }

    override fun onConflictDoNothing(vararg targetProps: KPropExpression<*>) {
        conflictDoNothing = true
        conflictProps.clear()
        conflictProps.addAll(targetProps.map { extractPropColumn(it) })
    }

    fun execute(con: SqlConnection?): Int = executeUpdate(con)

    protected fun executeUpdate(con: SqlConnection?): Int = runtime.update(con, buildCommand())

    protected fun buildCommand(): SqlCommand {
        val source = NativeBaseQueryRegistry.find(sourceTable)
            ?: throw IllegalStateException("Insert source table is not produced by a native base query")
        val context = SqlRenderContext(runtime.dialectName)
        val mysqlStyle = runtime.dialectName == "mysql" || runtime.dialectName == "mariadb"
        context.append(if (conflictDoNothing && mysqlStyle) "insert ignore into " else "insert into ")
            .append(nativeTableName(type))
        if (assignments.isNotEmpty()) {
            context.append(" (")
            assignments.forEachIndexed { i, (_, column, _) ->
                if (i != 0) context.append(", ")
                context.append(column)
            }
            context.append(")")
        }
        context.append(" select ")
        assignments.forEachIndexed { i, (_, _, expr) ->
            if (i != 0) context.append(", ")
            expr.render(context)
        }
        appendSqlSourceQuery(context, source.state, ensureWhereClause = conflictDoNothing)
        if (conflictDoNothing && !mysqlStyle) {
            context.append(" on conflict")
            if (conflictProps.isNotEmpty()) {
                context.append(" (")
                conflictProps.forEachIndexed { i, (_, column) ->
                    if (i != 0) context.append(", ")
                    context.append(column)
                }
                context.append(")")
            }
            context.append(" do nothing")
        }
        return context.buildCommand()
    }
}

internal class NativeInsertReturningCommand<E : Any, B : KPropsLike>(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    sourceTable: B,
    table: KNonNullTableEx<E>
) : NativeInsertCommand<E, B>(runtime, type, sourceTable, table), KMutableInsertReturning<E, B> {
    private val returning = NativeReturningSupport(runtime, type, table)

    override fun <T> returning(selection: Selection<T>): KSelectionExecutable<T> =
        returning.returning({ executeUpdate(it) }, selection)

    override fun <T1, T2> returning(s1: Selection<T1>, s2: Selection<T2>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple2<T1, T2>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2) { org.babyfish.jimmer.sql.ast.tuple.Tuple2(it[0] as T1, it[1] as T2) }

    override fun <T1, T2, T3> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple3<T1, T2, T3>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3) { org.babyfish.jimmer.sql.ast.tuple.Tuple3(it[0] as T1, it[1] as T2, it[2] as T3) }

    override fun <T1, T2, T3, T4> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple4<T1, T2, T3, T4>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4) { org.babyfish.jimmer.sql.ast.tuple.Tuple4(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4) }

    override fun <T1, T2, T3, T4, T5> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple5<T1, T2, T3, T4, T5>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5) { org.babyfish.jimmer.sql.ast.tuple.Tuple5(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5) }

    override fun <T1, T2, T3, T4, T5, T6> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple6<T1, T2, T3, T4, T5, T6>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6) { org.babyfish.jimmer.sql.ast.tuple.Tuple6(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6) }

    override fun <T1, T2, T3, T4, T5, T6, T7> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7) { org.babyfish.jimmer.sql.ast.tuple.Tuple7(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7, s8) { org.babyfish.jimmer.sql.ast.tuple.Tuple8(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>, s9: Selection<T9>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7, s8, s9) { org.babyfish.jimmer.sql.ast.tuple.Tuple9(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8, it[8] as T9) }

    override fun <T> returning(mapper: TupleMapper<T>): KSelectionExecutable<T> =
        returning.returningMapper({ executeUpdate(it) }, mapper)
}

internal open class NativeUpsertCommand<E : Any, B : KPropsLike>(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    override val sourceTable: B,
    override val table: KNonNullTableEx<E>
) : KMutableUpsert<E, B> {
    private val keyCols = mutableListOf<Triple<ImmutableProp, String, ExpressionNode<*>>>()
    private val insertCols = mutableListOf<Triple<ImmutableProp, String, ExpressionNode<*>>>()
    private val updateCols = mutableListOf<Triple<ImmutableProp, String, ExpressionNode<*>>>()
    private val updatePredicates = mutableListOf<PredicateNode>()

    override fun <T : Any> key(target: KPropExpression<T>, source: KExpression<out T>) {
        val (prop, column) = extractPropColumn(target)
        keyCols.add(Triple(prop, column, source.nativeNode))
    }

    override fun <T : Any> insert(target: KPropExpression<T>, source: KExpression<out T>) {
        val (prop, column) = extractPropColumn(target)
        insertCols.add(Triple(prop, column, source.nativeNode))
    }

    override fun <T : Any> update(target: KPropExpression<T>, expression: KExpression<out T>) {
        val (prop, column) = extractPropColumn(target)
        updateCols.add(Triple(prop, column, expression.nativeNode))
    }

    override fun <T : Any> merge(target: KPropExpression<T>, source: KExpression<out T>) {
        val (prop, column) = extractPropColumn(target)
        val node = source.nativeNode
        insertCols.add(Triple(prop, column, node))
        updateCols.add(Triple(prop, column, ExcludedColumnNode(column)))
    }

    override fun <T : Any> merge(
        target: KPropExpression<T>,
        insertSource: KExpression<out T>,
        updateExpression: KExpression<out T>
    ) {
        val (prop, column) = extractPropColumn(target)
        insertCols.add(Triple(prop, column, insertSource.nativeNode))
        updateCols.add(Triple(prop, column, updateExpression.nativeNode))
    }

    override fun updateWhere(vararg predicates: KNonNullExpression<Boolean>?) {
        for (p in predicates) if (p != null) updatePredicates.add(p.nativeNode as? PredicateNode ?: error("Invalid upsert predicate"))
    }

    fun execute(con: SqlConnection?): Int = executeUpdate(con)

    protected fun executeUpdate(con: SqlConnection?): Int = runtime.update(con, buildCommand())

    protected fun buildCommand(): SqlCommand {
        val source = NativeBaseQueryRegistry.find(sourceTable)
            ?: throw IllegalStateException("Upsert source table is not produced by a native base query")
        val context = SqlRenderContext(runtime.dialectName)
        val mysqlStyle = runtime.dialectName == "mysql" || runtime.dialectName == "mariadb"
        val mysqlDoNothing = mysqlStyle && keyCols.isNotEmpty() && updateCols.isEmpty()
        context.append(if (mysqlDoNothing) "insert ignore into " else "insert into ")
            .append(nativeTableName(type))
        val versionProp = type.versionProp
        val versionDefault = if (
            versionProp != null &&
            keyCols.none { it.first === versionProp } &&
            insertCols.none { it.first === versionProp }
        ) {
            listOf(Triple(versionProp, nativeColumnName(versionProp), ConstantExpression(0, DbType.INT)))
        } else {
            emptyList()
        }
        val allInserts = (keyCols + insertCols + versionDefault).distinctBy { it.first.id }
        if (allInserts.isNotEmpty()) {
            context.append(" (")
            allInserts.forEachIndexed { i, (_, column, _) ->
                if (i != 0) context.append(", ")
                context.append(column)
            }
            context.append(")")
        }
        context.append(" select ")
        allInserts.forEachIndexed { i, (_, _, expr) ->
            if (i != 0) context.append(", ")
            expr.render(context)
        }
        appendSqlSourceQuery(context, source.state, ensureWhereClause = keyCols.isNotEmpty())
        if (keyCols.isNotEmpty()) {
            if (mysqlStyle) {
                if (updateCols.isNotEmpty()) {
                    context.append(" on duplicate key update ")
                    updateCols.forEachIndexed { i, (_, column, expr) ->
                        if (i != 0) context.append(", ")
                        context.append(column).append(" = ")
                        expr.render(context)
                    }
                }
            } else {
                context.append(" on conflict (")
                keyCols.forEachIndexed { i, (_, column, _) ->
                    if (i != 0) context.append(", ")
                    context.append(column)
                }
                context.append(")")
                if (updateCols.isEmpty()) {
                    context.append(" do nothing")
                } else {
                    context.append(" do update set ")
                    updateCols.forEachIndexed { i, (_, column, expr) ->
                        if (i != 0) context.append(", ")
                        context.append(column).append(" = ")
                        expr.render(context)
                    }
                    if (updatePredicates.isNotEmpty()) {
                        context.append(" where ")
                        updatePredicates.forEachIndexed { i, p ->
                            if (i != 0) context.append(" and ")
                            p.render(context)
                        }
                    }
                }
            }
        }
        return context.buildCommand()
    }
}

internal class NativeUpsertReturningCommand<E : Any, B : KPropsLike>(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    sourceTable: B,
    table: KNonNullTableEx<E>
) : NativeUpsertCommand<E, B>(runtime, type, sourceTable, table), KMutableUpsertReturning<E, B> {
    private val returning = NativeReturningSupport(runtime, type, table)

    override fun <T> returning(selection: Selection<T>): KSelectionExecutable<T> =
        returning.returning({ executeUpdate(it) }, selection)

    override fun <T1, T2> returning(s1: Selection<T1>, s2: Selection<T2>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple2<T1, T2>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2) { org.babyfish.jimmer.sql.ast.tuple.Tuple2(it[0] as T1, it[1] as T2) }

    override fun <T1, T2, T3> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple3<T1, T2, T3>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3) { org.babyfish.jimmer.sql.ast.tuple.Tuple3(it[0] as T1, it[1] as T2, it[2] as T3) }

    override fun <T1, T2, T3, T4> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple4<T1, T2, T3, T4>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4) { org.babyfish.jimmer.sql.ast.tuple.Tuple4(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4) }

    override fun <T1, T2, T3, T4, T5> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple5<T1, T2, T3, T4, T5>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5) { org.babyfish.jimmer.sql.ast.tuple.Tuple5(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5) }

    override fun <T1, T2, T3, T4, T5, T6> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple6<T1, T2, T3, T4, T5, T6>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6) { org.babyfish.jimmer.sql.ast.tuple.Tuple6(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6) }

    override fun <T1, T2, T3, T4, T5, T6, T7> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7) { org.babyfish.jimmer.sql.ast.tuple.Tuple7(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7, s8) { org.babyfish.jimmer.sql.ast.tuple.Tuple8(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8) }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> returning(s1: Selection<T1>, s2: Selection<T2>, s3: Selection<T3>, s4: Selection<T4>, s5: Selection<T5>, s6: Selection<T6>, s7: Selection<T7>, s8: Selection<T8>, s9: Selection<T9>): KSelectionExecutable<org.babyfish.jimmer.sql.ast.tuple.Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        returning.returningPair({ executeUpdate(it) }, s1, s2, s3, s4, s5, s6, s7, s8, s9) { org.babyfish.jimmer.sql.ast.tuple.Tuple9(it[0] as T1, it[1] as T2, it[2] as T3, it[3] as T4, it[4] as T5, it[5] as T6, it[6] as T7, it[7] as T8, it[8] as T9) }

    override fun <T> returning(mapper: TupleMapper<T>): KSelectionExecutable<T> =
        returning.returningMapper({ executeUpdate(it) }, mapper)
}

internal class NativeSelectionExecutable<T>(
    private val block: (SqlConnection?) -> List<T>
) : KSelectionExecutable<T> {
    override fun execute(con: SqlConnection?): List<T> = block(con)
    override fun stream(con: SqlConnection?): PlatformStream<T> {
        block(con)
        return object : PlatformStream<T> {}
    }
}

internal class NativeReturningSupport(
    private val runtime: NativeRuntime,
    private val type: ImmutableType,
    private val table: KNonNullTableEx<*>
) {
    private val root: NativeTableCore = (table as NativeNonNullTable<*>).core

    private fun <R> queryTarget(con: SqlConnection?, plans: List<NativeSelectionPlan<*>>, mapper: (List<Any?>) -> R): List<R> {
        val state = NativeQueryState(
            runtime, root.scope ?: NativeQueryScope(runtime, root), root,
            emptyList(), emptyList(), emptyList(), emptyList(), false, null, null, false, null
        )
        @Suppress("UNCHECKED_CAST")
        val query = NativeRootQueryImpl<org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable<Any>, R>(
            state, plans, mapper, table as org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable<Any>
        )
        return query.execute(con)
    }

    fun <T> returning(executeUpdate: (SqlConnection?) -> Int, selection: Selection<T>): KSelectionExecutable<T> =
        NativeSelectionExecutable { con ->
            executeUpdate(con)
            queryTarget(con, listOf(selectionPlanOf(selection))) { values -> values[0] as T }
        }

    fun <R> returningPair(
        executeUpdate: (SqlConnection?) -> Int,
        vararg selections: Selection<*>,
        creator: (Array<Any?>) -> R
    ): KSelectionExecutable<R> {
        val plans = selections.map { selectionPlanOf(it) }
        return NativeSelectionExecutable { con ->
            executeUpdate(con)
            queryTarget(con, plans) { values -> creator(values.toTypedArray()) }
        }
    }

    fun <T> returningMapper(
        executeUpdate: (SqlConnection?) -> Int,
        mapper: TupleMapper<T>
    ): KSelectionExecutable<T> {
        val plans = mapper.getSelections().map { selectionPlanOf(it) }
        return NativeSelectionExecutable { con ->
            executeUpdate(con)
            queryTarget(con, plans) { values -> mapper.createTuple(values.toTypedArray()) }
        }
    }
}
