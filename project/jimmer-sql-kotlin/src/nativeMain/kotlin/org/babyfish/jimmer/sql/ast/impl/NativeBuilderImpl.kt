package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NativeComparable
import org.babyfish.jimmer.sql.ast.NativeBuilder
import org.babyfish.jimmer.sql.ast.NativeContext
import org.babyfish.jimmer.sql.ast.NativeDateExpression
import org.babyfish.jimmer.sql.ast.NativeExpression
import org.babyfish.jimmer.sql.ast.NativeNumeric
import org.babyfish.jimmer.sql.ast.NativePredicate
import org.babyfish.jimmer.sql.ast.NativeString
import org.babyfish.jimmer.sql.ast.NativeTemporalExpression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.compat.PlatformTemporal

private class BuilderExpressionNode<T>(
    private val parts: List<Any>
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        for (part in parts) {
            when (part) {
                is String -> context.append(part)
                is ExpressionNode<*> -> part.render(context)
                else -> error("Unsupported builder part: $part")
            }
        }
    }
}

private class BuilderPredicateNode(
    private val parts: List<Any>
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        for (part in parts) {
            when (part) {
                is String -> context.append(part)
                is ExpressionNode<*> -> part.render(context)
                else -> error("Unsupported builder part: $part")
            }
        }
    }
}

private fun parseParts(
    sql: String,
    expressionNodes: List<ExpressionNode<*>>,
    valueNodes: List<ExpressionNode<*>>
): List<Any> {
    val result = mutableListOf<Any>()
    var start = 0
    var expressionIndex = 0
    var valueIndex = 0
    var inString = false
    var index = 0
    while (index < sql.length) {
        val ch = sql[index]
        if (ch == '\'') {
            inString = !inString
            index++
            continue
        }
        if (!inString && ch == '?' && expressionIndex < expressionNodes.size) {
            if (start < index) result += sql.substring(start, index)
            result += expressionNodes[expressionIndex++]
            start = index + 1
            index++
            continue
        }
        if (!inString && ch == '%' && index + 1 < sql.length) {
            val next = sql[index + 1]
            val nextNext = if (index + 2 < sql.length) sql[index + 2] else '\u0000'
            if ((next == 'e' || next == 'v') && !nextNext.isLetterOrDigit()) {
                if (start < index) result += sql.substring(start, index)
                result += if (next == 'e') {
                    if (expressionIndex >= expressionNodes.size) {
                        throw IllegalArgumentException("Not enough expressions")
                    }
                    expressionNodes[expressionIndex++]
                } else {
                    if (valueIndex >= valueNodes.size) {
                        throw IllegalArgumentException("Not enough values")
                    }
                    valueNodes[valueIndex++]
                }
                start = index + 2
                index += 2
                continue
            }
        }
        index++
    }
    if (start < sql.length) result += sql.substring(start)
    if (expressionIndex < expressionNodes.size) {
        throw IllegalArgumentException("Too many expressions")
    }
    if (valueIndex < valueNodes.size) {
        throw IllegalArgumentException("Too many values")
    }
    return result
}

abstract class BaseBuilder<T>(
    private val sql: String
) : NativeBuilder<T> {

    private val expressions = mutableListOf<ExpressionNode<*>>()
    private val values = mutableListOf<ExpressionNode<*>>()

    override fun expression(expression: Expression<*>): NativeBuilder<T> {
        expressions += expression.expressionNode()
        return this
    }

    override fun value(value: Any): NativeBuilder<T> {
        require(value !is Expression<*>) {
            "value() cannot accept expression, please call expression()"
        }
        values += ConstantExpression(value)
        return this
    }

    protected fun parts(): List<Any> = parseParts(sql, expressions, values)

    protected fun <X> expressionNode(): ExpressionNode<X> =
        BuilderExpressionNode(parts())
}

private class StrBuilder(sql: String) : BaseBuilder<String>(sql), NativeBuilder.Str {
    override fun expression(expression: Expression<*>): NativeBuilder.Str = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Str = apply { super.value(value) }
    override fun build(): StringExpression = NativeString(expressionNode())
}

private class CmpBuilder<T : Comparable<*>>(sql: String) : BaseBuilder<T>(sql), NativeBuilder.Cmp<T> {
    override fun expression(expression: Expression<*>): NativeBuilder.Cmp<T> = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Cmp<T> = apply { super.value(value) }
    override fun build(): ComparableExpression<T> = NativeComparable(expressionNode())
}

private class NumBuilder<N>(sql: String) : BaseBuilder<N>(sql), NativeBuilder.Num<N>
    where N : Number, N : Comparable<N> {
    override fun expression(expression: Expression<*>): NativeBuilder.Num<N> = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Num<N> = apply { super.value(value) }
    override fun build(): NumericExpression<N> = NativeNumeric(expressionNode())
}

private class PrdBuilder(sql: String) : BaseBuilder<Boolean>(sql), NativeBuilder.Prd {
    override fun expression(expression: Expression<*>): NativeBuilder.Prd = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Prd = apply { super.value(value) }
    override fun build(): Predicate = NativePredicate(BuilderPredicateNode(parts()))
}

private class DtBuilder<T>(sql: String) : BaseBuilder<T>(sql), NativeBuilder.Dt<T>
    where T : PlatformDate, T : Comparable<PlatformDate> {
    override fun expression(expression: Expression<*>): NativeBuilder.Dt<T> = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Dt<T> = apply { super.value(value) }
    override fun build(): DateExpression<T> = NativeDateExpression(expressionNode())
}

private class TpBuilder<T>(sql: String) : BaseBuilder<T>(sql), NativeBuilder.Tp<T>
    where T : PlatformTemporal, T : Comparable<T> {
    override fun expression(expression: Expression<*>): NativeBuilder.Tp<T> = apply { super.expression(expression) }
    override fun value(value: Any): NativeBuilder.Tp<T> = apply { super.value(value) }
    override fun build(): TemporalExpression<T> = NativeTemporalExpression(expressionNode())
}

object NativeBuilderImpl {
    fun parts(sql: String, expressions: List<*>, values: List<*>): List<Any> =
        parseParts(
            sql,
            expressions.filterIsInstance<Expression<*>>().map { it.expressionNode() },
            values.map { ConstantExpression(it) }
        )

    @Suppress("UNCHECKED_CAST")
    fun <T> any(type: PlatformClass<*>, sql: String): NativeBuilder<T> =
        when (type.getName()) {
            "kotlin.String", "java.lang.String" -> StrBuilder(sql) as NativeBuilder<T>
            "kotlin.Boolean", "java.lang.Boolean" -> PrdBuilder(sql) as NativeBuilder<T>
            else -> CmpBuilder<Comparable<*>>(sql) as NativeBuilder<T>
        }

    fun string(sql: String): NativeBuilder.Str = StrBuilder(sql)

    fun <T : Comparable<*>> comparable(
        type: PlatformClass<T>,
        sql: String
    ): NativeBuilder.Cmp<T> = CmpBuilder(sql)

    fun <N> numeric(sql: String): NativeBuilder.Num<N>
        where N : Number, N : Comparable<N> = NumBuilder(sql)

    fun predicate(sql: String): NativeBuilder.Prd = PrdBuilder(sql)
}
