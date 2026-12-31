package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.time.temporal.Temporal

class TemporalPlusExpression<T>(
    private var raw: TemporalExpression<T>,
    private var value: Expression<Long>,
    private val timeUnit: SqlTimeUnit
) : AbstractExpression<T>(), TemporalExpressionImplementor<T>
    where T : Temporal, T : Comparable<*> {

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw) || hasVirtualPredicate(value)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        raw = ctx.resolveVirtualPredicate(raw)
        value = ctx.resolveVirtualPredicate(value)
        return this
    }

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
        (value as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderTimePlus(
            builder,
            precedence(),
            raw as Ast,
            value as Ast,
            timeUnit
        )
    }

    @Suppress("UNCHECKED_CAST")
    override val type: Class<T>
        get() = (raw as ExpressionImplementor<T>).type

    override fun precedence(): Int = 0
}
