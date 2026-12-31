package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class ConcatExpression(
    private var first: Expression<String>,
    private var others: List<Expression<String>>
) : AbstractExpression<String>(), StringExpressionImplementor {

    override fun accept(visitor: AstVisitor) {
        (first as Ast).accept(visitor)
        for (other in others) {
            (other as Ast).accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("concat(")
        renderChild(first as Ast, builder)
        for (other in others) {
            builder.sql(", ")
            renderChild(other as Ast, builder)
        }
        builder.sql(")")
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(first) || hasVirtualPredicate(others)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        first = ctx.resolveVirtualPredicate(first)
        others = ctx.resolveVirtualPredicates(others)
        return this
    }

    override fun precedence(): Int = 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as ConcatExpression
        return first == other.first && others == other.others
    }

    override fun hashCode(): Int =
        Objects.hash(first, others)
}
