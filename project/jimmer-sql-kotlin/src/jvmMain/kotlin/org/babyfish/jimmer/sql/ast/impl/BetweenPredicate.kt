package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class BetweenPredicate(
    private val negative: Boolean,
    private var expression: Expression<*>,
    private var min: Expression<*>,
    private var max: Expression<*>
) : AbstractPredicate() {

    init {
        Literals.bind(min, expression)
        Literals.bind(min, expression)
    }

    override fun precedence(): Int = 7

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
        (min as Ast).accept(visitor)
        (max as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        renderChild(expression as Ast, builder)
        builder.sql(if (negative) " not between " else " between ")
        renderChild(min as Ast, builder)
        builder.sql(" and ")
        renderChild(max as Ast, builder)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression) ||
            hasVirtualPredicate(min) ||
            hasVirtualPredicate(max)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        min = ctx.resolveVirtualPredicate(min)
        max = ctx.resolveVirtualPredicate(max)
        return this
    }

    override fun not(): Predicate =
        BetweenPredicate(!negative, expression, min, max)

    override fun hashCode(): Int =
        Objects.hash(negative, expression, min, max)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BetweenPredicate) return false
        return negative == other.negative &&
            expression == other.expression &&
            min == other.min &&
            max == other.max
    }
}
