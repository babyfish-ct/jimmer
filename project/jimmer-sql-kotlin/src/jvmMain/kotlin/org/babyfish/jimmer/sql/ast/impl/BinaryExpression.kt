package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

abstract class BinaryExpression<N> protected constructor(
    override val type: Class<N>,
    private var left: Expression<N>,
    private var right: Expression<N>
) : AbstractExpression<N>(), NumericExpressionImplementor<N>
    where N : Number, N : Comparable<N> {

    protected abstract fun operator(): String

    override fun accept(visitor: AstVisitor) {
        Ast.of(left).accept(visitor)
        Ast.of(right).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        renderChild(Ast.of(left), builder)
        builder.sql(" ")
        builder.sql(operator())
        builder.sql(" ")
        renderChild(Ast.of(right), builder)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(left) || hasVirtualPredicate(right)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        left = ctx.resolveVirtualPredicate(left)
        right = ctx.resolveVirtualPredicate(right)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as BinaryExpression<*>
        return type == other.type && left == other.left && right == other.right
    }

    override fun hashCode(): Int =
        Objects.hash(type, left, right)

    class Plus<N>(
        type: Class<N>,
        left: Expression<N>,
        right: Expression<N>
    ) : BinaryExpression<N>(type, left, right) where N : Number, N : Comparable<N> {

        override fun precedence(): Int = ExpressionPrecedences.PLUS

        override fun operator(): String = "+"
    }

    class Minus<N>(
        type: Class<N>,
        left: Expression<N>,
        right: Expression<N>
    ) : BinaryExpression<N>(type, left, right) where N : Number, N : Comparable<N> {

        override fun precedence(): Int = ExpressionPrecedences.PLUS

        override fun operator(): String = "-"
    }

    class Times<N>(
        type: Class<N>,
        left: Expression<N>,
        right: Expression<N>
    ) : BinaryExpression<N>(type, left, right) where N : Number, N : Comparable<N> {

        override fun precedence(): Int = ExpressionPrecedences.TIMES

        override fun operator(): String = "*"
    }

    class Div<N>(
        type: Class<N>,
        left: Expression<N>,
        right: Expression<N>
    ) : BinaryExpression<N>(type, left, right) where N : Number, N : Comparable<N> {

        override fun precedence(): Int = ExpressionPrecedences.TIMES

        override fun operator(): String = "/"
    }

    class Rem<N>(
        type: Class<N>,
        left: Expression<N>,
        right: Expression<N>
    ) : BinaryExpression<N>(type, left, right) where N : Number, N : Comparable<N> {

        override fun precedence(): Int = ExpressionPrecedences.TIMES

        override fun operator(): String = "%"
    }
}
