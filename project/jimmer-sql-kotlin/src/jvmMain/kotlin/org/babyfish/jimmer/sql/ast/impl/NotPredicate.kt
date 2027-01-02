package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

open class NotPredicate(
    private val predicate: Predicate
) : AbstractPredicate() {

    override fun accept(visitor: AstVisitor) {
        (predicate as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("not ")
        renderChild(predicate as Ast, builder)
    }

    override fun precedence(): Int = ExpressionPrecedences.NOT

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NotPredicate) return false
        return predicate == other.predicate
    }

    override fun hashCode(): Int =
        Objects.hash(predicate)

    override fun toString(): String =
        "NotPredicate{predicate=$predicate}"

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(predicate)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast? {
        ctx.pushVirtualPredicateContext(VirtualPredicate.Op.AND)
        try {
            val newPredicate: Predicate? = ctx.resolveVirtualPredicate(predicate)
            if (newPredicate == null) {
                return null
            }
            return NotPredicate(newPredicate)
        } finally {
            ctx.popVirtualPredicateContext()
        }
    }
}
