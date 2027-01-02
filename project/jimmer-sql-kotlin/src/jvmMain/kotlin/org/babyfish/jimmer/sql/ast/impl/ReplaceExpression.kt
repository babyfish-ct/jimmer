package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class ReplaceExpression(
    private var raw: Expression<String>,
    private val target: String,
    private val replacement: String
) : AbstractExpression<String>(), StringExpressionImplementor {

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("replace(")
        (raw as Ast).renderTo(builder)
        builder.sql(", ")
        builder.rawVariable(target)
        builder.sql(", ")
        builder.rawVariable(replacement)
        builder.sql(")")
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        raw = ctx.resolveVirtualPredicate(raw)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as ReplaceExpression
        return raw == other.raw &&
            target == other.target &&
            replacement == other.replacement
    }

    override fun hashCode(): Int =
        Objects.hash(raw, target, replacement)
}
