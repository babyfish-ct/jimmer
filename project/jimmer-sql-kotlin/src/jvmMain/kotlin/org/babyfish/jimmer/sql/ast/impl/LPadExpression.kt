package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class LPadExpression(
    private var raw: Expression<String>,
    private var length: Expression<Int>,
    private var pad: Expression<String>
) : AbstractExpression<String>(), StringExpressionImplementor {

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
        (length as Ast).accept(visitor)
        (pad as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderLPad(
            builder,
            precedence(),
            raw as Ast,
            length as Ast,
            pad as Ast
        )
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw) ||
            hasVirtualPredicate(length) ||
            hasVirtualPredicate(pad)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        raw = ctx.resolveVirtualPredicate(raw)
        length = ctx.resolveVirtualPredicate(length)
        pad = ctx.resolveVirtualPredicate(pad)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as LPadExpression
        return raw == other.raw &&
            length == other.length &&
            pad == other.pad
    }

    override fun hashCode(): Int =
        Objects.hash(raw, length, pad)
}
