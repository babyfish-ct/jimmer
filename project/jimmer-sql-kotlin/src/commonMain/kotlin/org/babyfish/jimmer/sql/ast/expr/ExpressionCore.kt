package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext

/**
 * Common AST expression node. Nodes only render parameterized SQL into [SqlRenderContext];
 * they never execute SQL or access JDBC.
 */
interface ExpressionNode<T> {
    fun render(context: SqlRenderContext)
}

interface PredicateNode : ExpressionNode<Boolean> {
    fun and(other: PredicateNode): PredicateNode = LogicalPredicate("and", this, other)
    fun or(other: PredicateNode): PredicateNode = LogicalPredicate("or", this, other)
    fun not(): PredicateNode = NotPredicate(this)
}

data class ConstantExpression<T>(
    val value: T?,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.bind(value, type)
    }
}

object NullExpression : ExpressionNode<Nothing?> {
    override fun render(context: SqlRenderContext) {
        context.append("null")
    }
}

data class ColumnExpression<T>(
    val sql: String,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append(sql)
    }
}

data class RawExpression<T>(
    val sql: String,
    val parameters: List<ConstantExpression<*>> = emptyList()
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append(sql)
        parameters.forEach { it.render(context) }
    }
}

enum class BinaryOperator(val sql: String) {
    EQ("="),
    NE("<>"),
    LT("<"),
    LE("<="),
    GT(">"),
    GE(">="),
    PLUS("+"),
    MINUS("-"),
    MULTIPLY("*"),
    DIVIDE("/"),
    MOD("%")
}


data class ComparisonPredicate(
    val left: ExpressionNode<*>,
    val operator: BinaryOperator,
    val right: ExpressionNode<*>
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        val legacy = context.dialectName == null
        if (legacy) context.append("(")
        left.render(context)
        context.append(" ").append(operator.sql).append(" ")
        right.render(context)
        if (legacy) context.append(")")
    }
}

data class BinaryExpression<T>(
    val left: ExpressionNode<*>,
    val operator: BinaryOperator,
    val right: ExpressionNode<*>,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("(")
        left.render(context)
        context.append(" ").append(operator.sql).append(" ")
        right.render(context)
        context.append(")")
    }
}

data class UnaryExpression<T>(
    val operator: String,
    val expression: ExpressionNode<*>,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append(operator).append("(")
        expression.render(context)
        context.append(")")
    }
}

data class NullCheckPredicate(
    val expression: ExpressionNode<*>,
    val negated: Boolean
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        expression.render(context)
        context.append(if (negated) " is not null" else " is null")
    }
}

data class LogicalPredicate(
    val operator: String,
    val left: PredicateNode,
    val right: PredicateNode
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        if (context.dialectName == null) {
            context.append("(")
            left.render(context)
            context.append(" ").append(operator).append(" ")
            right.render(context)
            context.append(")")
            return
        }
        val precedence = predicatePrecedence(this)
        renderPredicateChild(context, left, precedence)
        context.append(" ").append(operator).append(" ")
        renderPredicateChild(context, right, precedence)
    }
}

data class BetweenPredicate(
    val expression: ExpressionNode<*>,
    val min: ExpressionNode<*>,
    val max: ExpressionNode<*>,
    val negated: Boolean = false
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        if (context.dialectName == null) {
            val logical = LogicalPredicate(
                "and",
                ComparisonPredicate(expression, BinaryOperator.GE, min),
                ComparisonPredicate(expression, BinaryOperator.LE, max)
            )
            if (negated) {
                context.append("not (")
                logical.render(context)
                context.append(")")
            } else {
                logical.render(context)
            }
            return
        }
        expression.render(context)
        context.append(if (negated) " not between " else " between ")
        min.render(context)
        context.append(" and ")
        max.render(context)
    }
}

data class NotPredicate(val expression: PredicateNode) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        if (context.dialectName == null) {
            context.append("not (")
            expression.render(context)
            context.append(")")
            return
        }
        context.append("not ")
        renderPredicateChild(context, expression, predicatePrecedence(this))
    }
}

internal fun predicatePrecedence(node: PredicateNode): Int = when (node) {
    is ComparisonPredicate -> 4
    is NotPredicate -> 5
    is LogicalPredicate -> if (node.operator.equals("and", ignoreCase = true)) 6 else 7
    is BetweenPredicate -> 7
    else -> 0
}

internal fun renderPredicateChild(
    context: SqlRenderContext,
    node: PredicateNode,
    parentPrecedence: Int
) {
    if (predicatePrecedence(node) > parentPrecedence) {
        context.append("(")
        node.render(context)
        context.append(")")
    } else {
        node.render(context)
    }
}

data class InPredicate<T>(
    val expression: ExpressionNode<T>,
    val values: List<ExpressionNode<T>>,
    val negated: Boolean = false,
    val nullable: Boolean = false
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        if (values.isEmpty()) {
            context.append(if (negated) "1 = 1" else "1 = 0")
            return
        }
        expression.render(context)
        context.append(if (negated) " not in (" else " in (")
        values.forEachIndexed { index, value ->
            if (index != 0) context.append(", ")
            value.render(context)
        }
        context.append(")")
    }
}

enum class LikeClauseKind { LIKE, ILIKE }

data class LikePredicate(
    val expression: ExpressionNode<*>,
    val pattern: ExpressionNode<*>,
    val mode: LikeMode = LikeMode.ANYWHERE,
    val caseInsensitive: Boolean = false,
    val negated: Boolean = false
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        val dialect = context.dialectName
        val lowerLike = caseInsensitive &&
            (dialect == "sqlite" || dialect == "mysql" || dialect == "mariadb" || dialect == "default")
        if (lowerLike) {
            if (negated) context.append("not (")
            context.append("lower(")
            expression.render(context)
            context.append(") like ")
            pattern.render(context)
            if (negated) context.append(")")
            return
        }
        expression.render(context)
        context.append(if (negated) " not " else " ")
        context.append(if (caseInsensitive) "ilike " else "like ")
        pattern.render(context)
    }
}

data class FunctionExpression<T>(
    val name: String,
    val arguments: List<ExpressionNode<*>>,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append(name).append("(")
        arguments.forEachIndexed { index, argument ->
            if (index != 0) context.append(", ")
            argument.render(context)
        }
        context.append(")")
    }
}

data class CoalesceExpression<T>(
    val expressions: List<ExpressionNode<T>>
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("coalesce(")
        expressions.forEachIndexed { index, expression ->
            if (index != 0) context.append(", ")
            expression.render(context)
        }
        context.append(")")
    }
}

data class WhenClause<T>(
    val condition: PredicateNode,
    val result: ExpressionNode<T>
)

data class CaseExpression<T>(
    val whens: List<WhenClause<T>>,
    val elseExpression: ExpressionNode<T>? = null,
    val operand: ExpressionNode<*>? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("case")
        if (operand != null) {
            context.append(" ")
            operand.render(context)
        }
        for (clause in whens) {
            context.append(" when ")
            clause.condition.render(context)
            context.append(" then ")
            clause.result.render(context)
        }
        if (elseExpression != null) {
            context.append(" else ")
            elseExpression.render(context)
        }
        context.append(" end")
    }
}

enum class AggregationKind { COUNT, COUNT_DISTINCT, SUM, MIN, MAX, AVG }

data class AggregationExpression<T>(
    val kind: AggregationKind,
    val expression: ExpressionNode<*>? = null,
    val type: DbType? = null
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        val name = when (kind) {
            AggregationKind.COUNT -> "count"
            AggregationKind.COUNT_DISTINCT -> "count"
            AggregationKind.SUM -> "sum"
            AggregationKind.MIN -> "min"
            AggregationKind.MAX -> "max"
            AggregationKind.AVG -> "avg"
        }
        context.append(name).append("(")
        if (kind == AggregationKind.COUNT_DISTINCT) context.append("distinct ")
        if (expression == null) context.append("*") else expression.render(context)
        context.append(")")
    }
}

data class TupleExpression(
    val expressions: List<ExpressionNode<*>>
) : ExpressionNode<List<Any?>> {
    override fun render(context: SqlRenderContext) {
        context.append("(")
        expressions.forEachIndexed { index, expression ->
            if (index != 0) context.append(", ")
            expression.render(context)
        }
        context.append(")")
    }
}

fun <T> ExpressionNode<T>.eq(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.EQ, other)

fun <T> ExpressionNode<T>.ne(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.NE, other)

fun <T> ExpressionNode<T>.lt(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.LT, other)

fun <T> ExpressionNode<T>.le(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.LE, other)

fun <T> ExpressionNode<T>.gt(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.GT, other)

fun <T> ExpressionNode<T>.ge(other: ExpressionNode<T>): PredicateNode =
    ComparisonPredicate(this, BinaryOperator.GE, other)

fun <T> ExpressionNode<T>.isNull(): PredicateNode = NullCheckPredicate(this, false)
fun <T> ExpressionNode<T>.isNotNull(): PredicateNode = NullCheckPredicate(this, true)

fun <T> ExpressionNode<T>.inList(values: List<ExpressionNode<T>>): PredicateNode =
    InPredicate(this, values, negated = false)

fun <T> ExpressionNode<T>.notInList(values: List<ExpressionNode<T>>): PredicateNode =
    InPredicate(this, values, negated = true)

fun ExpressionNode<*>.like(pattern: ExpressionNode<*>, mode: LikeMode = LikeMode.ANYWHERE): PredicateNode =
    LikePredicate(this, pattern, mode)

fun <T> ExpressionNode<T>.coalesce(vararg defaults: ExpressionNode<T>): ExpressionNode<T> =
    CoalesceExpression(listOf(this) + defaults)

object Expressions {
    fun <T> constant(value: T?, type: DbType? = null): ExpressionNode<T> =
        ConstantExpression(value, type)

    fun column(sql: String, type: DbType? = null): ExpressionNode<Any?> =
        ColumnExpression(sql, type)

    fun raw(sql: String, vararg params: ConstantExpression<*>): ExpressionNode<Any?> =
        RawExpression(sql, params.toList())

    fun count(expression: ExpressionNode<*>? = null): ExpressionNode<Long> =
        AggregationExpression(AggregationKind.COUNT, expression, DbType.LONG)

    fun countDistinct(expression: ExpressionNode<*>): ExpressionNode<Long> =
        AggregationExpression(AggregationKind.COUNT_DISTINCT, expression, DbType.LONG)

    fun sum(expression: ExpressionNode<*>): ExpressionNode<Any?> =
        AggregationExpression(AggregationKind.SUM, expression)

    fun min(expression: ExpressionNode<*>): ExpressionNode<Any?> =
        AggregationExpression(AggregationKind.MIN, expression)

    fun max(expression: ExpressionNode<*>): ExpressionNode<Any?> =
        AggregationExpression(AggregationKind.MAX, expression)

    fun avg(expression: ExpressionNode<*>): ExpressionNode<Double> =
        AggregationExpression(AggregationKind.AVG, expression, DbType.DOUBLE)

    fun tuple(vararg expressions: ExpressionNode<*>): ExpressionNode<List<Any?>> =
        TupleExpression(expressions.toList())

    fun case(
        vararg whens: WhenClause<Any?>,
        elseExpression: ExpressionNode<Any?>? = null
    ): ExpressionNode<Any?> = CaseExpression(whens.toList(), elseExpression)
}
