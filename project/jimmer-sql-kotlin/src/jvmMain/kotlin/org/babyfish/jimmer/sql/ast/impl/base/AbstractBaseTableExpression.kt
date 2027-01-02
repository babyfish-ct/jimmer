package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

abstract class AbstractBaseTableExpression<T, E : ExpressionImplementor<T>>(
    private val rawValue: E,
    val baseTableOwner: BaseTableOwner
) : ExpressionImplementor<T>, Ast {

    fun raw(): E = rawValue

    protected open fun rawAst(): Ast = rawValue as Ast

    override val type: Class<T>
        get() = rawValue.type

    final override fun precedence(): Int = rawValue.precedence()

    final override fun accept(visitor: AstVisitor) {
        val ctx = visitor.astContext
        val replacement = ctx.getMutationExpressionReplacement(this)
        if (replacement != null) {
            if (replacement is Ast) {
                replacement.accept(visitor)
            }
            return
        }
        visitor.visitBaseTableExpression(baseTableOwner, this)
        baseTableOwner.visitOwnerStatementChain(ctx) { rawAst().accept(visitor) }
    }

    final override fun renderTo(builder: AbstractSqlBuilder<*>) {
        renderWithMutationReplacement(builder, Runnable { renderWithoutReplacement(builder) })
    }

    protected abstract fun renderWithoutReplacement(builder: AbstractSqlBuilder<*>)

    protected fun renderWithMutationReplacement(
        builder: AbstractSqlBuilder<*>,
        renderWithoutReplacement: Runnable
    ) {
        val replacement = builder.getMutationExpressionReplacement(this)
        if (replacement is Ast) {
            replacement.renderTo(builder)
        } else if (replacement != null) {
            builder.sql(replacement as String)
        } else {
            renderWithoutReplacement.run()
        }
    }

    final override fun hasVirtualPredicate(): Boolean = rawAst().hasVirtualPredicate()

    final override fun resolveVirtualPredicate(ctx: AstContext): Ast? =
        rawAst().resolveVirtualPredicate(ctx)
}
