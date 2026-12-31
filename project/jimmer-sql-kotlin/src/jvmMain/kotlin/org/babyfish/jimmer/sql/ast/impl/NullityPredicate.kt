package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.IsNullUtils
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Objects

class NullityPredicate(
    private var expression: Expression<*>,
    private val negative: Boolean
) : AbstractPredicate() {

    init {
        if (!negative) {
            val expression = this.expression
            if (expression is PropExpression<*>) {
                IsNullUtils.isValidIsNullExpression(expression as PropExpressionImplementor<*>)
            }
        }
    }

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val expression = expression
        if (expression is PropExpression<*>) {
            val propExpr = expression as PropExpressionImplementor<*>
            val partial = propExpr.getPartial(
                builder.sqlClient().metadataStrategy
            )
            if (partial != null) {
                val tableImplementor = TableProxies.resolve(
                    propExpr.table,
                    builder.astContext
                )
                val prop = propExpr.prop
                builder.enter(AbstractSqlBuilder.ScopeType.AND)
                for (column in partial) {
                    builder.separator()
                    tableImplementor.renderSelection(
                        prop,
                        propExpr.isRawId,
                        builder,
                        SingleColumn(column, false, null, null)
                    )
                    if (negative) {
                        builder.sql(" is not null")
                    } else {
                        builder.sql(" is null")
                    }
                }
                builder.leave()
                return
            }
        }
        renderChild(expression as Ast, builder)
        if (negative) {
            builder.sql(" is not null")
        } else {
            builder.sql(" is null")
        }
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        return this
    }

    override fun precedence(): Int = 0

    override fun not(): Predicate =
        NullityPredicate(expression, !negative)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NullityPredicate) return false
        return negative == other.negative && expression == other.expression
    }

    override fun hashCode(): Int =
        Objects.hash(expression, negative)
}
