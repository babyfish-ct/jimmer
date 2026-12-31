package org.babyfish.jimmer.sql.kt.ast.expression

import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.sql.ast.asLegacyExpression
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import org.babyfish.jimmer.sql.ast.impl.LikePattern
import org.babyfish.jimmer.sql.kt.impl.asScalarOperand
import org.babyfish.jimmer.sql.ast.expr.*
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import kotlin.reflect.KClass
import org.babyfish.jimmer.sql.kt.ast.query.KMutableSubQuery
import org.babyfish.jimmer.sql.kt.ast.query.KTypedSubQuery
import org.babyfish.jimmer.sql.kt.ast.table.KTable
import org.babyfish.jimmer.sql.kt.ast.expression.impl.CaseStarter
import org.babyfish.jimmer.sql.kt.ast.expression.impl.SimpleCaseStarter
import org.babyfish.jimmer.sql.kt.ast.expression.impl.NativeDsl
import org.babyfish.jimmer.sql.kt.ast.expression.impl.NativePartsExpression
import org.babyfish.jimmer.sql.kt.impl.NativeColumnNode
import org.babyfish.jimmer.sql.kt.impl.NativeEmbeddedInPredicate
import org.babyfish.jimmer.sql.kt.impl.NativeEmbeddedNode
import org.babyfish.jimmer.sql.kt.impl.NativeEmbeddedNullPredicate
import org.babyfish.jimmer.sql.kt.impl.NativeEmbeddedValuePredicate

/**
 * Native Kotlin expression DSL backed by the common [ExpressionNode] model.
 */
internal open class NativeNonNullKExpression<T : Any>(
    val node: ExpressionNode<T>
) : KNonNullExpression<T>

internal open class NativeNullableKExpression<T : Any>(
    val node: ExpressionNode<T>
) : KNullableExpression<T>

@Suppress("UNCHECKED_CAST")
internal val KExpression<*>.nativeNode: ExpressionNode<Any?>
    get() = when (this) {
        is NativeNonNullKExpression<*> -> node as ExpressionNode<Any?>
        is NativeNullableKExpression<*> -> node as ExpressionNode<Any?>
        else -> throw IllegalArgumentException("Unsupported native KExpression implementation: ${this::class}")
    }

@Suppress("UNCHECKED_CAST")
private fun <T : Any> KExpression<T>.nodeOf(): ExpressionNode<T> = nativeNode as ExpressionNode<T>

private fun <T : Any> nonNull(value: ExpressionNode<T>): KNonNullExpression<T> =
    NativeNonNullKExpression(value)

private fun <T : Any> nullable(value: ExpressionNode<T>): KNullableExpression<T> =
    NativeNullableKExpression(value)

private class BooleanConstantPredicate(private val value: Boolean) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        context.append(if (value) "true" else "false")
    }
}

@Suppress("UNCHECKED_CAST")
fun <T : Any> value(value: T): KNonNullExpression<T> =
    when (value) {
        is KNonNullExpression<*> -> value as KNonNullExpression<T>
        is KNullableExpression<*> -> (value as KNullableExpression<T>).asNonNull()
        else -> nonNull(ConstantExpression(value))
    }

fun value(value: Boolean): KNonNullExpression<Boolean> =
    nonNull(BooleanConstantPredicate(value))

private class LiteralExpressionNode<T : Any>(
    private val value: T
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        when (value) {
            is Number -> context.append(value.toString())
            is Boolean -> context.append(if (value) "true" else "false")
            is String -> context.append("'").append(value.replace("'", "''")).append("'")
            else -> context.bind(value)
        }
    }
}

fun <T : Any> constant(value: T): KNonNullExpression<T> =
    nonNull(LiteralExpressionNode(value))

fun constant(value: Boolean): KNonNullExpression<Boolean> =
    nonNull(BooleanConstantPredicate(value))

fun <T : Any> KNonNullExpression<T>.asNullable(): KNullableExpression<T> =
    nullable(nodeOf())

fun <T : Any> KNullableExpression<T>.asNonNull(): KNonNullExpression<T> =
    nonNull(nodeOf())

fun <T : Any> nullValue(): KNullableExpression<T> =
    nullable(NullExpression as ExpressionNode<T>)

fun <T : Any> nullValue(type: KClass<T>): KNullableExpression<T> =
    nullValue()

fun <T : Any> sql(sql: String): KNonNullExpression<T> =
    nonNull(RawExpression(sql))

fun <T : Any> sql(type: KClass<T>, sql: String): KNonNullExpression<T> =
    sql(sql)

fun <T : Any> sql(
    type: KClass<T>,
    sql: String,
    vararg expressions: KExpression<*>
): KNonNullExpression<T> = sql(sql, *expressions)

fun <T : Any> sql(
    type: KClass<T>,
    sql: String,
    block: NativeDsl.() -> Unit
): KNonNullExpression<T> = sql(sql, block)

private class NativeSqlTemplateExpression<T : Any>(
    private val sql: String,
    private val arguments: List<ExpressionNode<*>>
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        val text = StringBuilder()
        var index = 0
        for (ch in sql) {
            if (ch == '?' && index < arguments.size) {
                if (text.isNotEmpty()) {
                    context.append(text.toString())
                    text.clear()
                }
                arguments[index++].render(context)
            } else {
                text.append(ch)
            }
        }
        if (text.isNotEmpty()) {
            context.append(text.toString())
        }
        if (index != arguments.size) {
            throw IllegalArgumentException(
                "SQL template expects ${index} expression(s), but ${arguments.size} were provided"
            )
        }
    }
}

fun <T : Any> sql(sql: String, vararg expressions: KExpression<*>): KNonNullExpression<T> =
    nonNull(NativeSqlTemplateExpression(sql, expressions.map { it.nativeNode }))

fun <T : Any> sqlNullable(sql: String): KNullableExpression<T> =
    nullable(RawExpression(sql))

fun <T : Any> sqlNullable(type: KClass<T>, sql: String): KNullableExpression<T> =
    sqlNullable(sql)

fun <T : Any> sqlNullable(
    type: KClass<T>,
    sql: String,
    vararg expressions: KExpression<*>
): KNullableExpression<T> = sqlNullable(sql, *expressions)

fun <T : Any> sqlNullable(
    type: KClass<T>,
    sql: String,
    block: NativeDsl.() -> Unit
): KNullableExpression<T> = sqlNullable(sql, block)

fun <T : Any> sqlNullable(sql: String, vararg expressions: KExpression<*>): KNullableExpression<T> =
    nullable(NativeSqlTemplateExpression(sql, expressions.map { it.nativeNode }))

fun <T : Any> sql(sql: String, block: NativeDsl.() -> Unit): KNonNullExpression<T> {
    val dsl = NativeDsl(sql)
    dsl.block()
    return nonNull(NativePartsExpression(dsl.parts()))
}

fun <T : Any> sqlNullable(sql: String, block: NativeDsl.() -> Unit): KNullableExpression<T> {
    val dsl = NativeDsl(sql)
    dsl.block()
    return nullable(NativePartsExpression(dsl.parts()))
}

infix fun <T : Any> KExpression<T>.eq(right: KExpression<T>): KNonNullExpression<Boolean> =
    when {
        right.nativeNode === NullExpression -> isNull()
        nativeNode === NullExpression -> right.isNull()
        else -> nonNull(nodeOf().eq(right.nodeOf().asScalarOperand()))
    }

infix fun <T : Any> KExpression<T>.eq(right: T?): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedValuePredicate(node, right, negated = false))
    }
    return if (right == null) isNull() else nonNull(nodeOf().eq(constantFor(nodeOf(), right)))
}

infix fun <T : Any> KExpression<T>.ne(right: T?): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedValuePredicate(node, right, negated = true))
    }
    return if (right == null) isNotNull() else nonNull(nodeOf().ne(constantFor(nodeOf(), right)))
}

infix fun <T : Any> KExpression<T>.ne(right: KExpression<T>): KNonNullExpression<Boolean> =
    when {
        right.nativeNode === NullExpression -> isNotNull()
        nativeNode === NullExpression -> right.isNotNull()
        else -> nonNull(nodeOf().ne(right.nodeOf().asScalarOperand()))
    }

fun <T : Any> KExpression<T>.eqIf(condition: Boolean, right: T?): KNonNullExpression<Boolean>? =
    if (condition && right != null && right != "") nonNull(nodeOf().eq(constantFor(nodeOf(), right))) else null

fun <T : Any> KExpression<T>.eqIf(right: T?): KNonNullExpression<Boolean>? =
    eqIf(true, right)

fun <T : Any> KExpression<T>.neIf(condition: Boolean, right: T?): KNonNullExpression<Boolean>? =
    if (condition && right != null && right != "") nonNull(nodeOf().ne(constantFor(nodeOf(), right))) else null

fun <T : Any> KExpression<T>.neIf(right: T?): KNonNullExpression<Boolean>? =
    neIf(true, right)

fun KExpression<*>.isNull(): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedNullPredicate(node, negated = false))
    }
    return nonNull(node.isNull())
}

fun KExpression<*>.isNotNull(): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedNullPredicate(node, negated = true))
    }
    return nonNull(node.isNotNull())
}

infix fun <T : Any> KExpression<T>.`in`(values: Collection<T>): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedInPredicate(node, values, nullable = false, negated = false))
    }
    return nonNull(nodeOf().inList(values.map { constantFor(nodeOf(), it) }))
}

infix fun <T : Any> KExpression<T>.notIn(values: Collection<T>): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedInPredicate(node, values, nullable = false, negated = true))
    }
    return nonNull(nodeOf().notInList(values.map { constantFor(nodeOf(), it) }))
}

fun <T : Any> KExpression<T>.nullableIn(values: Collection<T>): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedInPredicate(node, values, nullable = true, negated = false))
    }
    return nonNull(InPredicate(nodeOf(), values.map { constantFor(nodeOf(), it) }, nullable = true))
}

infix fun <T : Any> KExpression<T>.valueIn(values: Collection<T>): KNonNullExpression<Boolean> =
    `in`(values)

infix fun <T : Any> KExpression<T>.valueNotIn(values: Collection<T>): KNonNullExpression<Boolean> =
    notIn(values)

internal class SubQueryInPredicate(
    internal val left: ExpressionNode<*>,
    internal val query: ExpressionNode<*>,
    internal val negated: Boolean
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        left.render(context)
        context.append(if (negated) " not in (" else " in (")
        query.render(context)
        context.append(")")
    }
}

infix fun <T : Any> KExpression<T>.valueIn(
    subQuery: KTypedSubQuery<T>
): KNonNullExpression<Boolean> =
    nonNull(SubQueryInPredicate(nodeOf(), subQueryNode(subQuery), negated = false))

infix fun <T : Any> KExpression<T>.valueNotIn(
    subQuery: KTypedSubQuery<T>
): KNonNullExpression<Boolean> =
    nonNull(SubQueryInPredicate(nodeOf(), subQueryNode(subQuery), negated = true))

infix fun <T : Any> KExpression<T>.expressionIn(
    operands: Collection<KNonNullExpression<T>>
): KNonNullExpression<Boolean> {
    @Suppress("UNCHECKED_CAST")
    val nodes = operands.map { it.nativeNode as ExpressionNode<T> }
    return nonNull(InPredicate(nodeOf(), nodes))
}

infix fun <T : Any> KExpression<T>.expressionNotIn(
    operands: Collection<KNonNullExpression<T>>
): KNonNullExpression<Boolean> {
    @Suppress("UNCHECKED_CAST")
    val nodes = operands.map { it.nativeNode as ExpressionNode<T> }
    return nonNull(InPredicate(nodeOf(), nodes, negated = true))
}

@Suppress("UNCHECKED_CAST")
private fun <T> nullableConstant(value: T?): ExpressionNode<T> =
    ConstantExpression<Any?>(value) as ExpressionNode<T>

@Suppress("UNCHECKED_CAST")
private fun <T> constantFor(left: ExpressionNode<*>, value: T?): ConstantExpression<T> {
    val prop = (left as? NativeColumnNode<*>)?.prop
    val normalized: Any? = if (value is Enum<*> && prop != null) {
        prop.enumSqlNames?.getOrNull(value.ordinal) ?: value.name
    } else {
        value
    }
    return ConstantExpression(normalized as T)
}

infix fun <T : Any> KExpression<T>.nullableValueIn(
    values: Collection<T?>
): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedInPredicate(node, values, nullable = true, negated = false))
    }
    return nonNull(
        InPredicate(
            nodeOf(),
            values.map { nullableConstant(it) },
            nullable = true
        )
    )
}

infix fun <T : Any> KExpression<T>.nullableValueNotIn(
    values: Collection<T?>
): KNonNullExpression<Boolean> {
    val node = nativeNode
    if (node is NativeEmbeddedNode<*>) {
        return nonNull(NativeEmbeddedInPredicate(node, values, nullable = true, negated = true))
    }
    return nonNull(
        InPredicate(
            nodeOf(),
            values.map { nullableConstant(it) },
            negated = true,
            nullable = true
        )
    )
}

infix fun <E : Any> KTable<E>.eq(right: KTable<E>): KNonNullExpression<Boolean> =
    nonNull(
        ComparisonPredicate(
            getId<Any>().nativeNode,
            BinaryOperator.EQ,
            right.getId<Any>().nativeNode
        )
    )

infix fun <E : Any> KTable<E>.ne(right: KTable<E>): KNonNullExpression<Boolean> =
    nonNull(
        ComparisonPredicate(
            getId<Any>().nativeNode,
            BinaryOperator.NE,
            right.getId<Any>().nativeNode
        )
    )

fun <T : Any> KExpression<T>.inIf(
    condition: Boolean,
    values: Collection<T>?
): KNonNullExpression<Boolean>? =
    if (condition && values != null) `in`(values) else null

fun <T : Any> KExpression<T>.inIf(values: Collection<T>?): KNonNullExpression<Boolean>? =
    inIf(true, values)

fun <T : Any> KExpression<T>.notInIf(
    condition: Boolean,
    values: Collection<T>?
): KNonNullExpression<Boolean>? =
    if (condition && values != null) notIn(values) else null

fun <T : Any> KExpression<T>.notInIf(values: Collection<T>?): KNonNullExpression<Boolean>? =
    notInIf(true, values)

fun <T : Any> KExpression<T>.nullableInIf(
    condition: Boolean,
    values: Collection<T>?
): KNonNullExpression<Boolean>? =
    if (condition && values != null) nullableIn(values) else null

fun <T : Any> KExpression<T>.nullableInIf(values: Collection<T>?): KNonNullExpression<Boolean>? =
    nullableInIf(true, values)

infix fun <T : Comparable<T>> KExpression<T>.lt(right: KExpression<T>): KNonNullExpression<Boolean> =
    nonNull(nodeOf().lt(right.nodeOf().asScalarOperand()))

infix fun <T : Comparable<T>> KExpression<T>.lt(right: T): KNonNullExpression<Boolean> =
    nonNull(nodeOf().lt(constantFor(nodeOf(), right)))

infix fun <T : Comparable<T>> KExpression<T>.le(right: KExpression<T>): KNonNullExpression<Boolean> =
    nonNull(nodeOf().le(right.nodeOf().asScalarOperand()))

infix fun <T : Comparable<T>> KExpression<T>.le(right: T): KNonNullExpression<Boolean> =
    nonNull(nodeOf().le(constantFor(nodeOf(), right)))

infix fun <T : Comparable<T>> KExpression<T>.gt(right: KExpression<T>): KNonNullExpression<Boolean> =
    nonNull(nodeOf().gt(right.nodeOf().asScalarOperand()))

infix fun <T : Comparable<T>> KExpression<T>.gt(right: T): KNonNullExpression<Boolean> =
    nonNull(nodeOf().gt(constantFor(nodeOf(), right)))

infix fun <T : Comparable<T>> KExpression<T>.ge(right: KExpression<T>): KNonNullExpression<Boolean> =
    nonNull(nodeOf().ge(right.nodeOf().asScalarOperand()))

infix fun <T : Comparable<T>> KExpression<T>.ge(right: T): KNonNullExpression<Boolean> =
    nonNull(nodeOf().ge(constantFor(nodeOf(), right)))

fun <T : Comparable<T>> KExpression<T>.between(min: T, max: T): KNonNullExpression<Boolean> =
    nonNull(
        BetweenPredicate(
            nodeOf(),
            constantFor(nodeOf(), min),
            constantFor(nodeOf(), max)
        )
    )

fun <T : Comparable<T>> KExpression<T>.between(
    min: KExpression<T>,
    max: KExpression<T>
): KNonNullExpression<Boolean> =
    nonNull(BetweenPredicate(nodeOf(), min.nodeOf(), max.nodeOf()))

fun <T : Comparable<T>> KExpression<T>.notBetween(min: T, max: T): KNonNullExpression<Boolean> =
    nonNull(
        BetweenPredicate(
            nodeOf(),
            constantFor(nodeOf(), min),
            constantFor(nodeOf(), max),
            negated = true
        )
    )

fun <T : Comparable<T>> KExpression<T>.notBetween(
    min: KExpression<T>,
    max: KExpression<T>
): KNonNullExpression<Boolean> =
    nonNull(BetweenPredicate(nodeOf(), min.nodeOf(), max.nodeOf(), negated = true))

fun KNonNullExpression<Boolean>.not(): KNonNullExpression<Boolean> =
    nonNull((nativeNode as PredicateNode).not())

infix fun KNonNullExpression<Boolean>.and(other: KNonNullExpression<Boolean>): KNonNullExpression<Boolean> =
    nonNull((nativeNode as PredicateNode).and(other.nativeNode as PredicateNode))

infix fun KNonNullExpression<Boolean>.or(other: KNonNullExpression<Boolean>): KNonNullExpression<Boolean> =
    nonNull((nativeNode as PredicateNode).or(other.nativeNode as PredicateNode))

fun and(vararg predicates: KNonNullExpression<Boolean>?): KNonNullExpression<Boolean>? =
    predicates.filterNotNull().reduceOrNull { left, right -> left and right }

fun or(vararg predicates: KNonNullExpression<Boolean>?): KNonNullExpression<Boolean>? =
    predicates.filterNotNull().reduceOrNull { left, right -> left or right }

fun not(predicate: KNonNullExpression<Boolean>?): KNonNullExpression<Boolean>? =
    predicate?.not()

operator fun <N : Number> KExpression<N>.plus(right: KExpression<N>): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.PLUS, right.nativeNode))

operator fun <N : Number> KExpression<N>.plus(right: N): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.PLUS, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.plus(right: KNonNullExpression<N>): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.PLUS, right.nativeNode))

operator fun <N : Number> KNonNullExpression<N>.plus(right: N): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.PLUS, ConstantExpression(right)))

operator fun <N : Number> KExpression<N>.minus(right: KExpression<N>): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MINUS, right.nativeNode))

operator fun <N : Number> KExpression<N>.minus(right: N): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MINUS, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.minus(right: KNonNullExpression<N>): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MINUS, right.nativeNode))

operator fun <N : Number> KNonNullExpression<N>.minus(right: N): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MINUS, ConstantExpression(right)))

operator fun <N : Number> KExpression<N>.times(right: KExpression<N>): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MULTIPLY, right.nativeNode))

operator fun <N : Number> KExpression<N>.times(right: N): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MULTIPLY, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.times(right: KNonNullExpression<N>): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MULTIPLY, right.nativeNode))

operator fun <N : Number> KNonNullExpression<N>.times(right: N): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MULTIPLY, ConstantExpression(right)))

operator fun <N : Number> KExpression<N>.div(right: KExpression<N>): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.DIVIDE, right.nativeNode))

operator fun <N : Number> KExpression<N>.div(right: N): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.DIVIDE, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.div(right: KNonNullExpression<N>): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.DIVIDE, right.nativeNode))

operator fun <N : Number> KNonNullExpression<N>.div(right: N): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.DIVIDE, ConstantExpression(right)))

operator fun <N : Number> KExpression<N>.rem(right: KExpression<N>): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MOD, right.nativeNode))

operator fun <N : Number> KExpression<N>.rem(right: N): KNullableExpression<N> =
    nullable(BinaryExpression(nativeNode, BinaryOperator.MOD, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.rem(right: KNonNullExpression<N>): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MOD, right.nativeNode))

operator fun <N : Number> KNonNullExpression<N>.rem(right: N): KNonNullExpression<N> =
    nonNull(BinaryExpression(nativeNode, BinaryOperator.MOD, ConstantExpression(right)))

operator fun <N : Number> KNonNullExpression<N>.unaryPlus(): KNonNullExpression<N> = this

operator fun <N : Number> KNullableExpression<N>.unaryPlus(): KNullableExpression<N> = this

operator fun <N : Number> KNonNullExpression<N>.unaryMinus(): KNonNullExpression<N> =
    nonNull(UnaryExpression("-", nativeNode, DbType.OTHER))

operator fun <N : Number> KNullableExpression<N>.unaryMinus(): KNullableExpression<N> =
    nullable(UnaryExpression("-", nativeNode, DbType.OTHER))

fun KNonNullExpression<String>.upper(): KNonNullExpression<String> =
    nonNull(UnaryExpression("upper", nativeNode, DbType.STRING))

fun KNullableExpression<String>.upper(): KNullableExpression<String> =
    nullable(UnaryExpression("upper", nativeNode, DbType.STRING))

fun KNonNullExpression<String>.lower(): KNonNullExpression<String> =
    nonNull(UnaryExpression("lower", nativeNode, DbType.STRING))

fun KNullableExpression<String>.lower(): KNullableExpression<String> =
    nullable(UnaryExpression("lower", nativeNode, DbType.STRING))

fun KNonNullExpression<String>.trim(): KNonNullExpression<String> =
    nonNull(UnaryExpression("trim", nativeNode, DbType.STRING))

fun KNullableExpression<String>.trim(): KNullableExpression<String> =
    nullable(UnaryExpression("trim", nativeNode, DbType.STRING))

fun KNonNullExpression<String>.length(): KNonNullExpression<Int> =
    nonNull(UnaryExpression("length", nativeNode, DbType.INT))

fun KNullableExpression<String>.length(): KNullableExpression<Int> =
    nullable(UnaryExpression("length", nativeNode, DbType.INT))

infix fun KExpression<String>.like(pattern: String): KNonNullExpression<Boolean> =
    like(pattern, LikeMode.ANYWHERE)

fun KExpression<String>.like(pattern: String, mode: LikeMode): KNonNullExpression<Boolean> =
    nonNull(
        nativeNode.like(
            ConstantExpression(LikePattern.of(pattern, mode), DbType.STRING),
            mode
        )
    )

fun KExpression<String>.like(
    pattern: KExpression<String>,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> =
    nonNull(nativeNode.like(pattern.nodeOf(), mode))

infix fun KExpression<String>.ilike(pattern: String): KNonNullExpression<Boolean> =
    ilike(pattern, LikeMode.ANYWHERE)

fun KExpression<String>.likeIf(
    pattern: String?,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean>? =
    pattern?.takeIf { it.isNotEmpty() || mode == LikeMode.EXACT }?.let { like(it, mode) }

infix fun KExpression<String>.likeIf(pattern: String?): KNonNullExpression<Boolean>? =
    likeIf(pattern, LikeMode.ANYWHERE)

fun KExpression<String>.ilikeIf(
    pattern: String?,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean>? =
    pattern?.takeIf { it.isNotEmpty() || mode == LikeMode.EXACT }?.let { ilike(it, mode) }

infix fun KExpression<String>.ilikeIf(pattern: String?): KNonNullExpression<Boolean>? =
    ilikeIf(pattern, LikeMode.ANYWHERE)

fun KExpression<String>.ilike(pattern: String, mode: LikeMode): KNonNullExpression<Boolean> =
    nonNull(
        LikePredicate(
            nodeOf(),
            ConstantExpression(LikePattern.of(pattern, mode).lowercase(), DbType.STRING),
            mode,
            caseInsensitive = true
        )
    )

fun KExpression<String>.ilike(
    pattern: KExpression<String>,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> =
    nonNull(LikePredicate(nodeOf(), pattern.nodeOf(), mode, caseInsensitive = true))

infix fun KExpression<String>.notLike(pattern: String): KNonNullExpression<Boolean> =
    like(pattern).not()

fun KExpression<String>.notLike(
    pattern: String,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> = like(pattern, mode).not()

fun KExpression<String>.notLike(
    pattern: KExpression<String>,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> = like(pattern, mode).not()

fun KExpression<String>.notIlike(
    pattern: String,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> = ilike(pattern, mode).not()

fun KExpression<String>.notIlike(
    pattern: KExpression<String>,
    mode: LikeMode = LikeMode.ANYWHERE
): KNonNullExpression<Boolean> = ilike(pattern, mode).not()

private class NativePositionExpression(
    private val substring: ExpressionNode<String>,
    private val raw: ExpressionNode<String>,
    private val start: ExpressionNode<Int>?
) : ExpressionNode<Int> {
    override fun render(context: SqlRenderContext) {
        context.append("position(")
        substring.render(context)
        context.append(" in ")
        raw.render(context)
        if (start != null) {
            context.append(", ")
            start.render(context)
        }
        context.append(")")
    }
}

fun KNonNullExpression<String>.position(
    substring: String,
    start: Int? = null
): KNonNullExpression<Int> = nonNull(
    NativePositionExpression(
        ConstantExpression(substring),
        nodeOf(),
        start?.let { ConstantExpression(it) }
    )
)

fun KNullableExpression<String>.position(
    substring: String,
    start: Int? = null
): KNullableExpression<Int> = nullable(
    NativePositionExpression(
        ConstantExpression(substring),
        nativeNode as ExpressionNode<String>,
        start?.let { ConstantExpression(it) }
    )
)

fun KNonNullExpression<String>.position(
    substring: KNonNullExpression<String>,
    start: Int? = null
): KNonNullExpression<Int> = nonNull(
    NativePositionExpression(
        substring.nodeOf(),
        nodeOf(),
        start?.let { ConstantExpression(it) }
    )
)

fun KNullableExpression<String>.position(
    substring: KNonNullExpression<String>,
    start: Int? = null
): KNullableExpression<Int> = nullable(
    NativePositionExpression(
        substring.nodeOf(),
        nativeNode as ExpressionNode<String>,
        start?.let { ConstantExpression(it) }
    )
)

fun KNonNullExpression<String>.replace(
    target: String,
    replacement: String
): KNonNullExpression<String> =
    nonNull(
        FunctionExpression(
            "replace",
            listOf(nodeOf(), ConstantExpression(target), ConstantExpression(replacement))
        )
    )

fun KNullableExpression<String>.replace(
    target: String,
    replacement: String
): KNullableExpression<String> =
    nullable(
        FunctionExpression(
            "replace",
            listOf(nativeNode as ExpressionNode<String>, ConstantExpression(target), ConstantExpression(replacement))
        )
    )

fun KNonNullExpression<String>.reverse(): KNonNullExpression<String> =
    nonNull(FunctionExpression("reverse", listOf(nodeOf())))

fun KNullableExpression<String>.reverse(): KNullableExpression<String> =
    nullable(FunctionExpression("reverse", listOf(nativeNode as ExpressionNode<String>)))

fun concat(vararg expressions: KNonNullExpression<String>): KNonNullExpression<String> =
    nonNull(concatNode(expressions.map { it.nativeNode }))

fun concat(vararg expressions: KExpression<String>): KNullableExpression<String> =
    nullable(concatNode(expressions.map { it.nativeNode }))


@Suppress("UNCHECKED_CAST")
private fun <T> selectionNode(selection: Selection<T>): ExpressionNode<T> =
    when (selection) {
        is KExpression<*> -> (selection as KExpression<Any>).nativeNode as ExpressionNode<T>
        else -> throw IllegalArgumentException("Unsupported selection in native tuple expression: $selection")
    }

@Suppress("UNCHECKED_CAST")
private fun <T> tupleNode(vararg selections: Selection<*>): ExpressionNode<T> =
    TupleExpression(selections.map { selectionNode(it) }) as ExpressionNode<T>

fun <T1, T2> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>
): KNonNullExpression<Tuple2<T1, T2>> =
    nonNull(tupleNode<Tuple2<T1, T2>>(selection1, selection2))

fun <T1, T2, T3> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>
): KNonNullExpression<Tuple3<T1, T2, T3>> =
    nonNull(tupleNode<Tuple3<T1, T2, T3>>(selection1, selection2, selection3))

fun <T1, T2, T3, T4> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>
): KNonNullExpression<Tuple4<T1, T2, T3, T4>> =
    nonNull(tupleNode<Tuple4<T1, T2, T3, T4>>(selection1, selection2, selection3, selection4))

fun <T1, T2, T3, T4, T5> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>,
    selection5: Selection<T5>
): KNonNullExpression<Tuple5<T1, T2, T3, T4, T5>> =
    nonNull(tupleNode<Tuple5<T1, T2, T3, T4, T5>>(selection1, selection2, selection3, selection4, selection5))

fun <T1, T2, T3, T4, T5, T6> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>,
    selection5: Selection<T5>,
    selection6: Selection<T6>
): KNonNullExpression<Tuple6<T1, T2, T3, T4, T5, T6>> =
    nonNull(tupleNode<Tuple6<T1, T2, T3, T4, T5, T6>>(selection1, selection2, selection3, selection4, selection5, selection6))

fun <T1, T2, T3, T4, T5, T6, T7> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>,
    selection5: Selection<T5>,
    selection6: Selection<T6>,
    selection7: Selection<T7>
): KNonNullExpression<Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
    nonNull(tupleNode<Tuple7<T1, T2, T3, T4, T5, T6, T7>>(selection1, selection2, selection3, selection4, selection5, selection6, selection7))

fun <T1, T2, T3, T4, T5, T6, T7, T8> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>,
    selection5: Selection<T5>,
    selection6: Selection<T6>,
    selection7: Selection<T7>,
    selection8: Selection<T8>
): KNonNullExpression<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
    nonNull(tupleNode<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(selection1, selection2, selection3, selection4, selection5, selection6, selection7, selection8))

fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> tuple(
    selection1: Selection<T1>,
    selection2: Selection<T2>,
    selection3: Selection<T3>,
    selection4: Selection<T4>,
    selection5: Selection<T5>,
    selection6: Selection<T6>,
    selection7: Selection<T7>,
    selection8: Selection<T8>,
    selection9: Selection<T9>
): KNonNullExpression<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
    nonNull(tupleNode<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(selection1, selection2, selection3, selection4, selection5, selection6, selection7, selection8, selection9))

fun rowCount(): KNonNullExpression<Long> =
    nonNull(Expressions.count() as ExpressionNode<Long>)

fun <T : Any> case(value: KExpression<T>): SimpleCaseStarter<T> =
    SimpleCaseStarter(value)

fun case(): CaseStarter = CaseStarter

fun KExpression<*>.asc(): Order =
    Order(
        @Suppress("UNCHECKED_CAST")
        (nativeNode as ExpressionNode<Any?>).asLegacyExpression(),
        OrderMode.ASC,
        NullOrderMode.UNSPECIFIED
    )

fun KExpression<*>.desc(): Order =
    Order(
        @Suppress("UNCHECKED_CAST")
        (nativeNode as ExpressionNode<Any?>).asLegacyExpression(),
        OrderMode.DESC,
        NullOrderMode.UNSPECIFIED
    )

fun count(expression: KExpression<*>, distinct: Boolean = false): KNonNullExpression<Long> =
    nonNull(
        if (distinct) Expressions.countDistinct(expression.nativeNode) as ExpressionNode<Long>
        else Expressions.count(expression.nativeNode) as ExpressionNode<Long>
    )

private class SubQueryFunctionExpression<T>(
    private val name: String,
    private val query: ExpressionNode<*>,
    private val negated: Boolean = false
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        if (negated) context.append("not ")
        context.append(name).append("(")
        query.render(context)
        context.append(")")
    }
}

@Suppress("UNCHECKED_CAST")
private fun subQueryNode(query: KTypedSubQuery<*>): ExpressionNode<*> =
    when (query) {
        is KExpression<*> -> query.nativeNode
        else -> throw IllegalArgumentException("Unsupported native sub-query implementation: $query")
    }

fun <T : Any> all(subQuery: KTypedSubQuery.NonNull<T>): KNonNullExpression<T> =
    nonNull(SubQueryFunctionExpression("all", subQueryNode(subQuery)))

fun <T : Any> all(subQuery: KTypedSubQuery.Nullable<T>): KNullableExpression<T> =
    nullable(SubQueryFunctionExpression("all", subQueryNode(subQuery)))

fun <T : Any> any(subQuery: KTypedSubQuery.NonNull<T>): KNonNullExpression<T> =
    nonNull(SubQueryFunctionExpression("any", subQueryNode(subQuery)))

fun <T : Any> any(subQuery: KTypedSubQuery.Nullable<T>): KNullableExpression<T> =
    nullable(SubQueryFunctionExpression("any", subQueryNode(subQuery)))

internal class SubQueryExistsPredicate(
    internal val query: ExpressionNode<*>,
    internal val negated: Boolean
) : PredicateNode {
    override fun render(context: SqlRenderContext) {
        if (negated) context.append("not ")
        context.append("exists(")
        if (query is org.babyfish.jimmer.sql.kt.impl.NativeSubQueryNode) {
            query.renderExists(context)
        } else {
            query.render(context)
        }
        context.append(")")
    }
}

fun exists(subQuery: KTypedSubQuery<*>): KNonNullExpression<Boolean> =
    nonNull(SubQueryExistsPredicate(subQueryNode(subQuery), false))

fun notExists(subQuery: KTypedSubQuery<*>): KNonNullExpression<Boolean> =
    nonNull(SubQueryExistsPredicate(subQueryNode(subQuery), true))

fun exists(subQuery: KMutableSubQuery<*, *>): KNonNullExpression<Boolean> =
    exists(subQuery.select(constant(1)))

fun notExists(subQuery: KMutableSubQuery<*, *>): KNonNullExpression<Boolean> =
    notExists(subQuery.select(constant(1)))

fun count(table: KTable<*>, distinct: Boolean = false): KNonNullExpression<Long> =
    count(table.getId<Any>(), distinct)

fun <T : Comparable<T>> max(expression: KExpression<T>): KNullableExpression<T> {
    @Suppress("UNCHECKED_CAST")
    return nullable(Expressions.max(expression.nativeNode) as ExpressionNode<T>)
}

fun <T : Comparable<T>> min(expression: KExpression<T>): KNullableExpression<T> {
    @Suppress("UNCHECKED_CAST")
    return nullable(Expressions.min(expression.nativeNode) as ExpressionNode<T>)
}

fun <T : Number> sum(expression: KExpression<T>): KNullableExpression<T> {
    @Suppress("UNCHECKED_CAST")
    return nullable(Expressions.sum(expression.nativeNode) as ExpressionNode<T>)
}

fun sumAsLong(expression: KExpression<Int>): KNullableExpression<Long> {
    @Suppress("UNCHECKED_CAST")
    return nullable(Expressions.sum(expression.nativeNode) as ExpressionNode<Long>)
}

fun <T : Number> avg(expression: KExpression<T>): KNullableExpression<Double> =
    nullable(Expressions.avg(expression.nativeNode))

fun KNonNullExpression<String>.ltrim(): KNonNullExpression<String> =
    nonNull(UnaryExpression("ltrim", nativeNode, DbType.STRING))

fun KNullableExpression<String>.ltrim(): KNullableExpression<String> =
    nullable(UnaryExpression("ltrim", nativeNode, DbType.STRING))

fun KNonNullExpression<String>.rtrim(): KNonNullExpression<String> =
    nonNull(UnaryExpression("rtrim", nativeNode, DbType.STRING))

fun KNullableExpression<String>.rtrim(): KNullableExpression<String> =
    nullable(UnaryExpression("rtrim", nativeNode, DbType.STRING))

fun KNonNullExpression<String>.lpad(length: Int, pad: String): KNonNullExpression<String> =
    nonNull(FunctionExpression("lpad", listOf(nativeNode, ConstantExpression(length), ConstantExpression(pad)), DbType.STRING))

fun KNullableExpression<String>.lpad(length: Int, pad: String): KNullableExpression<String> =
    nullable(FunctionExpression("lpad", listOf(nativeNode, ConstantExpression(length), ConstantExpression(pad)), DbType.STRING))

fun KNonNullExpression<String>.lpad(length: KNonNullExpression<Int>, pad: String): KNonNullExpression<String> =
    nonNull(FunctionExpression("lpad", listOf(nativeNode, length.nativeNode, ConstantExpression(pad)), DbType.STRING))

fun KNullableExpression<String>.lpad(length: KNonNullExpression<Int>, pad: String): KNullableExpression<String> =
    nullable(FunctionExpression("lpad", listOf(nativeNode, length.nativeNode, ConstantExpression(pad)), DbType.STRING))

fun KNonNullExpression<String>.rpad(length: Int, pad: String): KNonNullExpression<String> =
    nonNull(FunctionExpression("rpad", listOf(nativeNode, ConstantExpression(length), ConstantExpression(pad)), DbType.STRING))

fun KNullableExpression<String>.rpad(length: Int, pad: String): KNullableExpression<String> =
    nullable(FunctionExpression("rpad", listOf(nativeNode, ConstantExpression(length), ConstantExpression(pad)), DbType.STRING))

fun KNonNullExpression<String>.rpad(length: KNonNullExpression<Int>, pad: String): KNonNullExpression<String> =
    nonNull(FunctionExpression("rpad", listOf(nativeNode, length.nativeNode, ConstantExpression(pad)), DbType.STRING))

fun KNullableExpression<String>.rpad(length: KNonNullExpression<Int>, pad: String): KNullableExpression<String> =
    nullable(FunctionExpression("rpad", listOf(nativeNode, length.nativeNode, ConstantExpression(pad)), DbType.STRING))

fun KNonNullExpression<String>.left(length: Int): KNonNullExpression<String> =
    nonNull(FunctionExpression("left", listOf(nativeNode, ConstantExpression(length)), DbType.STRING))

fun KNullableExpression<String>.left(length: Int): KNullableExpression<String> =
    nullable(FunctionExpression("left", listOf(nativeNode, ConstantExpression(length)), DbType.STRING))

fun KNonNullExpression<String>.left(length: KNonNullExpression<Int>): KNonNullExpression<String> =
    nonNull(FunctionExpression("left", listOf(nativeNode, length.nativeNode), DbType.STRING))

fun KNullableExpression<String>.left(length: KNonNullExpression<Int>): KNullableExpression<String> =
    nullable(FunctionExpression("left", listOf(nativeNode, length.nativeNode), DbType.STRING))

fun KNonNullExpression<String>.right(length: Int): KNonNullExpression<String> =
    nonNull(FunctionExpression("right", listOf(nativeNode, ConstantExpression(length)), DbType.STRING))

fun KNullableExpression<String>.right(length: Int): KNullableExpression<String> =
    nullable(FunctionExpression("right", listOf(nativeNode, ConstantExpression(length)), DbType.STRING))

fun KNonNullExpression<String>.right(length: KNonNullExpression<Int>): KNonNullExpression<String> =
    nonNull(FunctionExpression("right", listOf(nativeNode, length.nativeNode), DbType.STRING))

fun KNullableExpression<String>.right(length: KNonNullExpression<Int>): KNullableExpression<String> =
    nullable(FunctionExpression("right", listOf(nativeNode, length.nativeNode), DbType.STRING))

fun KNonNullExpression<String>.substring(start: Int, len: Int = 1): KNonNullExpression<String> =
    if (len == 1) nonNull(FunctionExpression("substring", listOf(nativeNode, ConstantExpression(start)), DbType.STRING))
    else nonNull(FunctionExpression("substring", listOf(nativeNode, ConstantExpression(start), ConstantExpression(len)), DbType.STRING))

fun KNullableExpression<String>.substring(start: Int, len: Int = 1): KNullableExpression<String> =
    if (len == 1) nullable(FunctionExpression("substring", listOf(nativeNode, ConstantExpression(start)), DbType.STRING))
    else nullable(FunctionExpression("substring", listOf(nativeNode, ConstantExpression(start), ConstantExpression(len)), DbType.STRING))

fun KNonNullExpression<String>.substring(
    start: KNonNullExpression<Int>,
    len: KNonNullExpression<Int>? = null
): KNonNullExpression<String> =
    nonNull(
        FunctionExpression(
            "substring",
            if (len == null) listOf(nativeNode, start.nativeNode)
            else listOf(nativeNode, start.nativeNode, len.nativeNode),
            DbType.STRING
        )
    )

fun KNullableExpression<String>.substring(
    start: KNonNullExpression<Int>,
    len: KNonNullExpression<Int>? = null
): KNullableExpression<String> =
    nullable(
        FunctionExpression(
            "substring",
            if (len == null) listOf(nativeNode, start.nativeNode)
            else listOf(nativeNode, start.nativeNode, len.nativeNode),
            DbType.STRING
        )
    )

fun KNonNullExpression<*>.count(): KNonNullExpression<Long> =
    nonNull(Expressions.count(nativeNode) as ExpressionNode<Long>)

fun KNonNullExpression<*>.count(distinct: Boolean): KNonNullExpression<Long> =
    nonNull(
        if (distinct) Expressions.countDistinct(nativeNode) as ExpressionNode<Long>
        else Expressions.count(nativeNode) as ExpressionNode<Long>
    )

@Suppress("UNCHECKED_CAST")
class NullableCoalesce<T : Any> internal constructor(
    private val expressions: List<KExpression<T>>
) {
    fun or(value: KNonNullExpression<T>): NonNullCoalesce<T> =
        NonNullCoalesce(expressions + value)

    fun or(value: T): NonNullCoalesce<T> =
        or(NativeNonNullKExpression(ConstantExpression(value)))

    fun or(value: KNullableExpression<T>): NullableCoalesce<T> =
        NullableCoalesce(expressions + value)

    fun end(): KNullableExpression<T> =
        NativeNullableKExpression(
            CoalesceExpression(
                expressions.map {
                    it.nativeNode as ExpressionNode<T>
                }
            )
        )
}

class NonNullCoalesce<T : Any> internal constructor(
    private val expressions: List<KExpression<T>>
) {
    fun end(): KNonNullExpression<T> =
        NativeNonNullKExpression(
            CoalesceExpression(
                expressions.map {
                    @Suppress("UNCHECKED_CAST")
                    (it.nativeNode as ExpressionNode<T>)
                }
            )
        )
}

@Suppress("UNCHECKED_CAST")
fun <T : Any> KNullableExpression<T>.coalesce(): NullableCoalesce<T> =
    NullableCoalesce(listOf(this))

fun <T : Any> KNullableExpression<T>.coalesce(value: T): KNonNullExpression<T> {
    val node = (nativeNode as ExpressionNode<T>).coalesce(ConstantExpression(value))
    return nonNull(node)
}

@Suppress("UNCHECKED_CAST")
fun <T : Any> KNullableExpression<T>.coalesce(value: KNonNullExpression<T>): KNonNullExpression<T> {
    val node = (nativeNode as ExpressionNode<T>).coalesce(value.nativeNode as ExpressionNode<T>)
    return nonNull(node)
}

private fun concatNode(nodes: List<ExpressionNode<*>>): ExpressionNode<String> {
    if (nodes.isEmpty()) return RawExpression("''")
    return FunctionExpression("concat", nodes, DbType.STRING)
}
