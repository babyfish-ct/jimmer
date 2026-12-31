package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates

open class InExpressionCollectionPredicate(
    private val negative: Boolean,
    private var expression: Expression<*>,
    private var operands: Collection<Expression<*>>
) : AbstractPredicate() {

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression) || hasVirtualPredicate(operands)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        val newOperands = ArrayList<Expression<*>>(operands.size)
        for (operand in operands) {
            newOperands.add(ctx.resolveVirtualPredicate(operand))
        }
        operands = newOperands
        return this
    }

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
        for (operand in operands) {
            (operand as Ast).accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        ComparisonPredicates.renderExpressionIn(
            negative,
            expression,
            operands,
            builder
        )
    }

    override fun precedence(): Int = 0

    override fun not(): Predicate =
        InExpressionCollectionPredicate(!negative, expression, operands)
}
