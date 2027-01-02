package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

class UnaryMinusExpression<N> private constructor(
    private var expression: NumericExpression<N>
) : AbstractExpression<N>(), NumericExpressionImplementor<N>
    where N : Number, N : Comparable<N> {

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        return this
    }

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("-")
        renderChild(expression as Ast, builder)
    }

    @Suppress("UNCHECKED_CAST")
    override val type: Class<N>
        get() = (expression as ExpressionImplementor<N>).type

    override fun precedence(): Int = 0

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <N> of(expr: NumericExpression<N>): NumericExpression<N>
            where N : Number, N : Comparable<N> =
            if (expr is UnaryMinusExpression<*>) {
                (expr as UnaryMinusExpression<N>).expression
            } else {
                UnaryMinusExpression(expr)
            }
    }
}
