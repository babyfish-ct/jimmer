package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Date

class DateDiffExpression<T>(
    private var raw: DateExpression<T>,
    private var other: Expression<T>,
    private val timeUnit: SqlTimeUnit
) : AbstractExpression<Float>(), NumericExpressionImplementor<Float>
    where T : Date, T : Comparable<Date> {

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw) || hasVirtualPredicate(other)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        raw = ctx.resolveVirtualPredicate(raw)
        other = ctx.resolveVirtualPredicate(other)
        return this
    }

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
        (other as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderTimeDiff(
            builder,
            precedence(),
            raw as Ast,
            other as Ast,
            timeUnit
        )
    }

    override val type: Class<Float>
        get() = Float::class.javaObjectType

    override fun precedence(): Int = 0
}
