package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import java.util.Objects

class InCollectionPredicate(
    private var expression: Expression<*>,
    private val values: Collection<*>,
    private val nullable: Boolean,
    private val negative: Boolean
) : AbstractPredicate() {

    override fun accept(visitor: AstVisitor) {
        Ast.of(expression).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        ComparisonPredicates.renderIn(
            nullable,
            negative,
            expression,
            values,
            builder
        )
    }

    override fun precedence(): Int = 0

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        return this
    }

    override fun not(): Predicate =
        InCollectionPredicate(expression, values, nullable, !negative)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InCollectionPredicate) return false
        return negative == other.negative &&
            expression == other.expression &&
            values == other.values
    }

    override fun hashCode(): Int =
        Objects.hash(expression, values, negative)
}
