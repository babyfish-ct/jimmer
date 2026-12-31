package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.sql.ast.expr.CaseExpression
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.NullExpression
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.ast.expr.WhenClause
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNullableKExpression
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode

private class ExpressionPredicate(private val node: ExpressionNode<*>) : PredicateNode {
    override fun render(context: org.babyfish.jimmer.sql.db.SqlRenderContext) {
        node.render(context)
    }
}

private fun <T : Any> exprNode(expression: KExpression<T>): ExpressionNode<T> =
    expression.nativeNode as ExpressionNode<T>

private fun <T : Any> nodeOf(value: T): ExpressionNode<T> = ConstantExpression(value)

internal data class Branch<R : Any>(
    val condition: KNonNullExpression<Boolean>,
    val value: KExpression<R>
)

internal data class SimpleBranch<T : Any, R : Any>(
    val condition: ExpressionNode<T>,
    val value: ExpressionNode<R>
)

private fun <R : Any> caseNode(
    branches: List<Branch<R>>,
    otherwise: ExpressionNode<R>
): CaseExpression<R> =
    CaseExpression(
        branches.map {
            WhenClause(ExpressionPredicate(exprNode(it.condition)), exprNode(it.value))
        },
        otherwise
    )

private fun <T : Any, R : Any> simpleCaseNode(
    operand: ExpressionNode<T>,
    branches: List<SimpleBranch<T, R>>,
    otherwise: ExpressionNode<R>
): CaseExpression<R> =
    CaseExpression(
        branches.map {
            WhenClause(ExpressionPredicate(it.condition), it.value)
        },
        otherwise,
        operand
    )

object CaseStarter {
    fun <R : Any> match(
        cond: KNonNullExpression<Boolean>,
        value: KNonNullExpression<R>
    ): NonNullCase<R> = NonNullCase(listOf(Branch(cond, value)))

    fun <R : Any> match(
        cond: KNonNullExpression<Boolean>,
        value: R
    ): NonNullCase<R> = match(cond, NativeNonNullKExpression(nodeOf(value)))

    fun <R : Any> match(
        cond: KNonNullExpression<Boolean>,
        value: KNullableExpression<R>
    ): NullableCase<R> = NullableCase(listOf(Branch(cond, value)))
}

class NonNullCase<R : Any> internal constructor(
    private val branches: List<Branch<R>>
) {
    fun match(
        cond: KNonNullExpression<Boolean>,
        value: KNonNullExpression<R>
    ): NonNullCase<R> = NonNullCase(branches + Branch(cond, value))

    fun match(
        cond: KNonNullExpression<Boolean>,
        value: R
    ): NonNullCase<R> = match(cond, NativeNonNullKExpression(nodeOf(value)))

    fun match(
        cond: KNonNullExpression<Boolean>,
        value: KNullableExpression<R>
    ): NullableCase<R> = NullableCase(branches + Branch(cond, value))

    fun otherwise(value: KNonNullExpression<R>): KNonNullExpression<R> =
        NativeNonNullKExpression(caseNode(branches, exprNode(value)))

    fun otherwise(value: R): KNonNullExpression<R> =
        otherwise(NativeNonNullKExpression(nodeOf(value)))

    fun otherwise(value: KNullableExpression<R>): KNullableExpression<R> =
        NativeNullableKExpression(caseNode(branches, exprNode(value)))

    fun otherwise(): KNullableExpression<R> =
        NativeNullableKExpression(
            caseNode(branches, NullExpression as ExpressionNode<R>)
        )
}

class NullableCase<R : Any> internal constructor(
    private val branches: List<Branch<R>>
) {
    fun match(
        cond: KNonNullExpression<Boolean>,
        value: KExpression<R>
    ): NullableCase<R> = NullableCase(branches + Branch(cond, value))

    fun match(
        cond: KNonNullExpression<Boolean>,
        value: R
    ): NullableCase<R> = match(cond, NativeNonNullKExpression(nodeOf(value)))

    fun otherwise(value: KExpression<R>): KNullableExpression<R> =
        NativeNullableKExpression(caseNode(branches, exprNode(value)))

    fun otherwise(value: R? = null): KNullableExpression<R> =
        if (value !== null) {
            otherwise(NativeNonNullKExpression(nodeOf(value)))
        } else {
            NativeNullableKExpression(
                caseNode(branches, NullExpression as ExpressionNode<R>)
            )
        }
}

class SimpleCaseStarter<T : Any> internal constructor(
    private val start: KExpression<T>
) {
    private val operand: ExpressionNode<T> = exprNode(start)

    fun <R : Any> match(
        condValue: KNonNullExpression<T>,
        value: KNonNullExpression<R>
    ): NonNullSimpleCase<T, R> =
        NonNullSimpleCase(
            operand,
            listOf(SimpleBranch(exprNode(condValue), exprNode(value)))
        )

    fun <R : Any> match(
        condValue: KNonNullExpression<T>,
        value: R
    ): NonNullSimpleCase<T, R> =
        match(condValue, NativeNonNullKExpression(nodeOf(value)))

    fun <R : Any> match(
        condValue: KNonNullExpression<T>,
        value: KNullableExpression<R>
    ): NullableSimpleCase<T, R> =
        NullableSimpleCase(
            operand,
            listOf(SimpleBranch(exprNode(condValue), exprNode(value)))
        )

    fun <R : Any> match(
        condValue: T,
        value: KNonNullExpression<R>
    ): NonNullSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), value)

    fun <R : Any> match(
        condValue: T,
        value: R
    ): NonNullSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), NativeNonNullKExpression(nodeOf(value)))

    fun <R : Any> match(
        condValue: T,
        value: KNullableExpression<R>
    ): NullableSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), value)
}

class NonNullSimpleCase<T : Any, R : Any> internal constructor(
    private val operand: ExpressionNode<T>,
    private val branches: List<SimpleBranch<T, R>>
) {
    fun match(
        condValue: KNonNullExpression<T>,
        value: KNonNullExpression<R>
    ): NonNullSimpleCase<T, R> =
        NonNullSimpleCase(operand, branches + SimpleBranch(exprNode(condValue), exprNode(value)))

    fun match(
        condValue: KNonNullExpression<T>,
        value: R
    ): NonNullSimpleCase<T, R> =
        match(condValue, NativeNonNullKExpression(nodeOf(value)))

    fun match(
        condValue: KNonNullExpression<T>,
        value: KNullableExpression<R>
    ): NullableSimpleCase<T, R> =
        NullableSimpleCase(operand, branches + SimpleBranch(exprNode(condValue), exprNode(value)))

    fun match(
        condValue: T,
        value: KNonNullExpression<R>
    ): NonNullSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), value)

    fun match(
        condValue: T,
        value: R
    ): NonNullSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), NativeNonNullKExpression(nodeOf(value)))

    fun match(
        condValue: T,
        value: KNullableExpression<R>
    ): NullableSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), value)

    fun otherwise(value: KNonNullExpression<R>): KNonNullExpression<R> =
        NativeNonNullKExpression(simpleCaseNode(operand, branches, exprNode(value)))

    fun otherwise(value: R): KNonNullExpression<R> =
        otherwise(NativeNonNullKExpression(nodeOf(value)))

    fun otherwise(value: KNullableExpression<R>): KNullableExpression<R> =
        NativeNullableKExpression(simpleCaseNode(operand, branches, exprNode(value)))

    fun otherwise(): KNullableExpression<R> =
        NativeNullableKExpression(
            simpleCaseNode(operand, branches, NullExpression as ExpressionNode<R>)
        )
}

class NullableSimpleCase<T : Any, R : Any> internal constructor(
    private val operand: ExpressionNode<T>,
    private val branches: List<SimpleBranch<T, R>>
) {
    fun match(
        condValue: KNonNullExpression<T>,
        value: KExpression<R>
    ): NullableSimpleCase<T, R> =
        NullableSimpleCase(operand, branches + SimpleBranch(exprNode(condValue), exprNode(value)))

    fun match(
        condValue: KNonNullExpression<T>,
        value: R
    ): NullableSimpleCase<T, R> =
        match(condValue, NativeNonNullKExpression(nodeOf(value)))

    fun match(
        condValue: T,
        value: KExpression<R>
    ): NullableSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), value)

    fun match(
        condValue: T,
        value: R
    ): NullableSimpleCase<T, R> =
        match(NativeNonNullKExpression(nodeOf(condValue)), NativeNonNullKExpression(nodeOf(value)))

    fun otherwise(value: KExpression<R>): KNullableExpression<R> =
        NativeNullableKExpression(simpleCaseNode(operand, branches, exprNode(value)))

    fun otherwise(value: R? = null): KNullableExpression<R> =
        if (value !== null) {
            otherwise(NativeNonNullKExpression(nodeOf(value)))
        } else {
            NativeNullableKExpression(
                simpleCaseNode(operand, branches, NullExpression as ExpressionNode<R>)
            )
        }
}
