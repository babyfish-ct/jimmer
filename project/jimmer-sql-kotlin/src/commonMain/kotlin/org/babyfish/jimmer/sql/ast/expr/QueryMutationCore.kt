package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlRenderContext

enum class JoinKind(val sql: String) {
    INNER("inner join"),
    LEFT("left join"),
    RIGHT("right join"),
    FULL("full join"),
    CROSS("cross join")
}

data class JoinSpec(
    val table: String,
    val alias: String? = null,
    val kind: JoinKind = JoinKind.INNER,
    val condition: PredicateNode? = null
)

data class OrderSpec(
    val expression: ExpressionNode<*>,
    val descending: Boolean = false,
    val nullsFirst: Boolean? = null
)

/**
 * Common SELECT AST builder. It only renders SQL/parameters; execution belongs to a
 * future database SPI executor and is intentionally absent.
 */
class SelectQueryBuilder(
    selections: List<ExpressionNode<*>>,
    private val dialectName: String? = null,
    private val bindLimitAsInt: Boolean = false
) {
    private val selections = selections.toMutableList()
    private var distinct = false
    private var table: String? = null
    private var alias: String? = null
    private var fromCommand: SqlCommand? = null
    private var prefixCommand: SqlCommand? = null
    private val joins = mutableListOf<JoinSpec>()
    private var wherePredicate: PredicateNode? = null
    private val groupBys = mutableListOf<ExpressionNode<*>>()
    private var havingPredicate: PredicateNode? = null
    private val orders = mutableListOf<OrderSpec>()
    private var limitValue: Long? = null
    private var offsetValue: Long? = null
    private var forUpdateValue = false

    fun distinct(value: Boolean = true): SelectQueryBuilder = apply { distinct = value }

    fun from(table: String, alias: String? = null): SelectQueryBuilder = apply {
        this.table = table
        this.alias = alias
        this.fromCommand = null
    }

    fun from(command: SqlCommand, alias: String? = null): SelectQueryBuilder = apply {
        this.table = null
        this.alias = alias
        this.fromCommand = command
    }

    fun prefix(command: SqlCommand): SelectQueryBuilder = apply {
        this.prefixCommand = command
    }

    fun join(
        table: String,
        alias: String? = null,
        kind: JoinKind = JoinKind.INNER,
        condition: PredicateNode? = null
    ): SelectQueryBuilder = apply {
        joins += JoinSpec(table, alias, kind, condition)
    }

    fun where(predicate: PredicateNode?): SelectQueryBuilder = apply {
        wherePredicate = if (wherePredicate == null) predicate else wherePredicate?.and(predicate ?: return@apply)
    }

    fun groupBy(vararg expressions: ExpressionNode<*>): SelectQueryBuilder = apply {
        groupBys += expressions
    }

    fun having(predicate: PredicateNode?): SelectQueryBuilder = apply {
        havingPredicate = predicate
    }

    fun orderBy(
        expression: ExpressionNode<*>,
        descending: Boolean = false,
        nullsFirst: Boolean? = null
    ): SelectQueryBuilder = apply {
        orders += OrderSpec(expression, descending, nullsFirst)
    }

    fun limit(limit: Long?): SelectQueryBuilder = apply { limitValue = limit }

    fun offset(offset: Long?): SelectQueryBuilder = apply { offsetValue = offset }

    fun forUpdate(enabled: Boolean = true): SelectQueryBuilder = apply { forUpdateValue = enabled }

    fun build(): SqlCommand {
        val context = SqlRenderContext(dialectName)
        prefixCommand?.let { context.appendCommand(it).append(" ") }
        context.append("select ")
        if (distinct) context.append("distinct ")
        selections.forEachIndexed { index, selection ->
            if (index != 0) context.append(", ")
            selection.render(context)
        }
        val table = this.table
        val tableAlias = this.alias
        val command = this.fromCommand
        if (command != null) {
            context.append(" from (").appendCommand(command).append(")")
            if (tableAlias != null) context.append(" ").append(tableAlias)
        } else if (table != null) {
            context.append(" from ").append(table)
            if (tableAlias != null) context.append(" ").append(tableAlias)
        }
        for (join in joins) {
            context.append(" ").append(join.kind.sql).append(" ").append(join.table)
            if (join.alias != null) context.append(" ").append(join.alias)
            if (join.condition != null) {
                context.append(" on ")
                join.condition.render(context)
            }
        }
        if (wherePredicate != null) {
            context.append(" where ")
            wherePredicate!!.render(context)
        }
        if (groupBys.isNotEmpty()) {
            context.append(" group by ")
            groupBys.forEachIndexed { index, expression ->
                if (index != 0) context.append(", ")
                expression.render(context)
            }
        }
        if (havingPredicate != null) {
            context.append(" having ")
            havingPredicate!!.render(context)
        }
        if (orders.isNotEmpty()) {
            context.append(" order by ")
            orders.forEachIndexed { index, order ->
                if (index != 0) context.append(", ")
                order.expression.render(context)
                if (order.descending) context.append(" desc") else context.append(" asc")
                if (order.nullsFirst != null) {
                    context.append(if (order.nullsFirst) " nulls first" else " nulls last")
                }
            }
        }
        if (limitValue != null) {
            if (bindLimitAsInt) {
                context.append(" limit ").bind(limitValue!!.toInt(), DbType.INT)
            } else {
                context.append(" limit ").bind(limitValue, DbType.LONG)
            }
        }
        if (offsetValue != null && offsetValue!! > 0L) {
            context.append(" offset ").bind(offsetValue, DbType.LONG)
        }
        if (forUpdateValue) {
            context.append(" for update")
        }
        return context.buildCommand()
    }
}

private class Assignment(val column: String, val expression: ExpressionNode<*>)

class InsertBuilder(
    private val table: String,
    private val columns: List<String>,
    private val values: List<ExpressionNode<*>>,
    private val dialectName: String? = null
) {
    private val returning = mutableListOf<String>()

    init {
        require(columns.size == values.size) {
            "columns and values must have same size: ${columns.size} != ${values.size}"
        }
    }

    fun returning(vararg columns: String): InsertBuilder = apply {
        returning += columns
    }

    fun build(): SqlCommand {
        val context = SqlRenderContext(dialectName)
        context.append("insert into ").append(table)
        if (columns.isNotEmpty()) {
            context.append(" (")
            columns.forEachIndexed { index, column ->
                if (index != 0) context.append(", ")
                context.append(column)
            }
            context.append(")")
        }
        context.append(" values (")
        values.forEachIndexed { index, value ->
            if (index != 0) context.append(", ")
            value.render(context)
        }
        context.append(")")
        if (returning.isNotEmpty()) {
            context.append(" returning ").append(returning.joinToString(", "))
        }
        return context.buildCommand()
    }
}

class UpdateBuilder(
    private val table: String,
    private val dialectName: String? = null
) {
    private val assignments = mutableListOf<Assignment>()
    private var predicate: PredicateNode? = null
    private val returning = mutableListOf<String>()

    fun set(column: String, value: ExpressionNode<*>): UpdateBuilder = apply {
        assignments += Assignment(column, value)
    }

    fun where(predicate: PredicateNode): UpdateBuilder = apply {
        val existing = this.predicate
        this.predicate = if (existing == null) predicate else existing.and(predicate)
    }

    fun returning(vararg columns: String): UpdateBuilder = apply { returning += columns }

    fun build(): SqlCommand {
        if (assignments.isEmpty()) throw IllegalStateException("update requires at least one assignment")
        val context = SqlRenderContext(dialectName)
        context.append("update ").append(table).append(" set ")
        assignments.forEachIndexed { index, assignment ->
            if (index != 0) context.append(", ")
            context.append(assignment.column).append(" = ")
            assignment.expression.render(context)
        }
        if (predicate != null) {
            context.append(" where ")
            predicate!!.render(context)
        }
        if (returning.isNotEmpty()) {
            context.append(" returning ").append(returning.joinToString(", "))
        }
        return context.buildCommand()
    }
}

class DeleteBuilder(
    private val table: String,
    private val dialectName: String? = null
) {
    private var predicate: PredicateNode? = null
    private val returning = mutableListOf<String>()

    fun where(predicate: PredicateNode): DeleteBuilder = apply { this.predicate = predicate }

    fun returning(vararg columns: String): DeleteBuilder = apply { returning += columns }

    fun build(): SqlCommand {
        val context = SqlRenderContext(dialectName)
        context.append("delete from ").append(table)
        if (predicate != null) {
            context.append(" where ")
            predicate!!.render(context)
        }
        if (returning.isNotEmpty()) {
            context.append(" returning ").append(returning.joinToString(", "))
        }
        return context.buildCommand()
    }
}

class UpsertBuilder(
    private val table: String,
    private val conflictColumns: List<String>,
    private val insertColumns: List<String>,
    private val insertValues: List<ExpressionNode<*>>,
    private val updateAssignments: List<Pair<String, ExpressionNode<*>>>,
    private val dialectName: String? = null
) {
    fun build(): SqlCommand {
        if (conflictColumns.isEmpty()) throw IllegalStateException("upsert requires conflict columns")
        if (insertColumns.size != insertValues.size) {
            throw IllegalArgumentException("insert columns and values must have same size")
        }
        val mysqlStyle = dialectName == "mysql" || dialectName == "mariadb"
        val context = SqlRenderContext(dialectName)
        if (mysqlStyle && updateAssignments.isEmpty()) {
            context.append("insert ignore into ").append(table).append(" (")
        } else {
            context.append("insert into ").append(table).append(" (")
        }
        insertColumns.forEachIndexed { index, column ->
            if (index != 0) context.append(", ")
            context.append(column)
        }
        context.append(") values (")
        insertValues.forEachIndexed { index, value ->
            if (index != 0) context.append(", ")
            value.render(context)
        }
        context.append(")")
        if (mysqlStyle) {
            if (updateAssignments.isNotEmpty()) {
                context.append(" on duplicate key update ")
                updateAssignments.forEachIndexed { index, (column, expression) ->
                    if (index != 0) context.append(", ")
                    context.append(column).append(" = ")
                    expression.render(context)
                }
            }
            return context.buildCommand()
        }
        context.append(" on conflict (")
        conflictColumns.forEachIndexed { index, column ->
            if (index != 0) context.append(", ")
            context.append(column)
        }
        context.append(")")
        if (updateAssignments.isEmpty()) {
            context.append(" do nothing")
        } else {
            context.append(" do update set ")
            updateAssignments.forEachIndexed { index, (column, expression) ->
                if (index != 0) context.append(", ")
                context.append(column).append(" = ")
                expression.render(context)
            }
        }
        return context.buildCommand()
    }
}
