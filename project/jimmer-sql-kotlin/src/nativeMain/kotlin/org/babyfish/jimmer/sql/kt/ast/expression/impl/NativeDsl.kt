package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode

class NativeDsl internal constructor(
    private val sql: String
) {
    private val expressions = mutableListOf<KExpression<*>>()
    private val values = mutableListOf<KExpression<*>>()

    fun <T : Any> expression(expression: KExpression<T>) {
        expressions += expression
    }

    fun <T : Any> value(value: T) {
        values += org.babyfish.jimmer.sql.kt.ast.expression.value(value)
    }

    internal fun parts(): List<Any> {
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
            if (!inString && ch == '%' && index + 1 < sql.length) {
                val next = sql[index + 1]
                val nextNext = if (index + 2 < sql.length) sql[index + 2] else '\u0000'
                if (next == 'e' || next == 'v') {
                    if (nextNext.isLetter() || nextNext.isDigit()) {
                        index++
                        continue
                    }
                    if (start < index) {
                        result += sql.substring(start, index)
                    }
                    val argument = if (next == 'e') {
                        if (expressionIndex >= expressions.size) {
                            throw IllegalArgumentException("Not enough expressions")
                        }
                        expressions[expressionIndex++]
                    } else {
                        if (valueIndex >= values.size) {
                            throw IllegalArgumentException("Not enough values")
                        }
                        values[valueIndex++]
                    }
                    result += org.babyfish.jimmer.sql.kt.impl.scalarExpressionNode(argument.nativeNode)
                    start = index + 2
                    index += 2
                    continue
                }
            }
            index++
        }
        if (start < sql.length) {
            result += sql.substring(start)
        }
        if (expressionIndex < expressions.size) {
            throw IllegalArgumentException("Too many expressions")
        }
        if (valueIndex < values.size) {
            throw IllegalArgumentException("Too many values")
        }
        return result
    }
}

internal class NativePartsExpression<T : Any>(
    private val parts: List<Any>
) : ExpressionNode<T> {
    internal fun materializeJoins() {
        for (part in parts) {
            if (part is ExpressionNode<*>) {
                org.babyfish.jimmer.sql.kt.impl.materializeExpressionJoins(part)
            }
        }
    }
    override fun render(context: SqlRenderContext) {
        for (part in parts) {
            when (part) {
                is String -> context.append(part)
                is ExpressionNode<*> -> part.render(context)
                else -> throw IllegalStateException("Unsupported SQL template part: $part")
            }
        }
    }
}
