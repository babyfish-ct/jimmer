package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

class PositionExpression(
    private var subStr: Expression<String>,
    private var raw: Expression<String>,
    start: Expression<Int>?
) : AbstractExpression<Int>(), NumericExpressionImplementor<Int> {

    private var start: Expression<Int>? = start

    init {
        val currentStart = this.start
        if (currentStart is LiteralExpressionImplementor<*> &&
            (currentStart as LiteralExpressionImplementor<Int>).getValue().equals(1)
        ) {
            this.start = null
        }
    }

    override val type: Class<Int>
        get() = Int::class.javaObjectType

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderPosition(
            builder,
            precedence(),
            subStr as Ast,
            raw as Ast,
            start as Ast?
        )
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        subStr = ctx.resolveVirtualPredicate(subStr)
        raw = ctx.resolveVirtualPredicate(raw)
        start = ctx.resolveVirtualPredicate(start)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as PositionExpression
        return subStr == other.subStr && raw == other.raw
    }

    override fun hashCode(): Int =
        Objects.hash(subStr, raw)
}
