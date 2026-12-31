package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import java.util.Objects

class InSubQueryPredicate(
    private var expression: Expression<*>,
    private var subQuery: TypedSubQuery<*>,
    private val negative: Boolean
) : AbstractPredicate() {

    override fun precedence(): Int = 0

    override fun not(): Predicate =
        InSubQueryPredicate(
            expression,
            subQuery,
            !negative
        )

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
        (subQuery as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        renderChild(expression as Ast, builder)
        builder.sql(if (negative) " not in " else " in ")
        renderChild(subQuery as Ast, builder)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression) || hasVirtualPredicate(subQuery)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        subQuery = ctx.resolveVirtualPredicate(subQuery)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InSubQueryPredicate) return false
        return negative == other.negative &&
            expression == other.expression &&
            subQuery == other.subQuery
    }

    override fun hashCode(): Int =
        Objects.hash(expression, subQuery, negative)
}
