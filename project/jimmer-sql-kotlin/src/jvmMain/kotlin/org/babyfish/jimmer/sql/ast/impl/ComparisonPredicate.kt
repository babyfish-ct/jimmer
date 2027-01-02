package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import java.util.Objects

abstract class ComparisonPredicate(
    @JvmField protected var left: Expression<*>,
    @JvmField protected var right: Expression<*>
) : AbstractPredicate() {

    init {
        Literals.bind(left, right)
        Literals.bind(right, left)
    }

    protected abstract fun operator(): String

    override fun accept(visitor: AstVisitor) {
        Ast.of(left).accept(visitor)
        Ast.of(right).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        ComparisonPredicates.renderCmp(
            operator(),
            left,
            right,
            builder
        )
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(left) || hasVirtualPredicate(right)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        left = ctx.resolveVirtualPredicate(left)
        right = ctx.resolveVirtualPredicate(right)
        return this
    }

    override fun precedence(): Int = ExpressionPrecedences.COMPARISON

    override fun hashCode(): Int =
        Objects.hash(left, right)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as ComparisonPredicate
        return left == other.left && right == other.right
    }

    class Eq(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = "="

        override fun not(): Predicate = Ne(left, right)
    }

    class Ne(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = "<>"

        override fun not(): Predicate = Eq(left, right)
    }

    class Lt(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = "<"

        override fun not(): Predicate = Ge(left, right)
    }

    class Le(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = "<="

        override fun not(): Predicate = Gt(left, right)
    }

    class Gt(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = ">"

        override fun not(): Predicate = Le(left, right)
    }

    class Ge(left: Expression<*>, right: Expression<*>) : ComparisonPredicate(left, right) {

        override fun operator(): String = ">="

        override fun not(): Predicate = Lt(left, right)
    }
}
