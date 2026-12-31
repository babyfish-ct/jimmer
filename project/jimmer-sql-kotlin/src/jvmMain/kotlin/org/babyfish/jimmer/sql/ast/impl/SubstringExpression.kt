package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class SubstringExpression(
    private var raw: Expression<String>,
    private var start: Expression<Int>,
    private var length: Expression<Int>?
) : AbstractExpression<String>(), StringExpressionImplementor {

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
        (start as Ast).accept(visitor)
        if (length != null) {
            (length as Ast).accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderSubString(
            builder,
            precedence(),
            raw as Ast,
            start as Ast,
            length as Ast?
        )
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw) ||
            hasVirtualPredicate(start) ||
            hasVirtualPredicate(length)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        raw = ctx.resolveVirtualPredicate(raw)
        start = ctx.resolveVirtualPredicate(start)
        length = ctx.resolveVirtualPredicate(length)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as SubstringExpression
        return raw == other.raw &&
            start == other.start &&
            length == other.length
    }

    override fun hashCode(): Int =
        Objects.hash(raw, start, length)
}
