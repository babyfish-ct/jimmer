package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.impl.query.MutableStatementImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

abstract class AbstractExpression<T> : ExpressionImplementor<T>, Ast {

    private var isLowestPrecedenceUsing = false

    private var hasVirtualPredicate: Boolean? = null

    protected fun renderChild(ast: Ast, builder: AbstractSqlBuilder<*>) {
        if (isLowestPrecedenceUsing ||
            ast !is ExpressionImplementor<*> ||
            ast.precedence() <= precedence()
        ) {
            ast.renderTo(builder)
        } else {
            builder.sql("(").space('\n')
            ast.renderTo(builder)
            builder.space('\n').sql(")")
        }
    }

    protected fun usingLowestPrecedence(block: Runnable) {
        if (isLowestPrecedenceUsing) {
            block.run()
        } else {
            isLowestPrecedenceUsing = true
            try {
                block.run()
            } finally {
                isLowestPrecedenceUsing = false
            }
        }
    }

    final override fun hasVirtualPredicate(): Boolean {
        var has = hasVirtualPredicate
        if (has == null) {
            has = determineHasVirtualPredicate()
            hasVirtualPredicate = has
        }
        return has
    }

    protected abstract fun determineHasVirtualPredicate(): Boolean

    final override fun resolveVirtualPredicate(ctx: AstContext): Ast? {
        if (!hasVirtualPredicate()) {
            return this
        }
        return onResolveVirtualPredicate(ctx)
    }

    protected abstract fun onResolveVirtualPredicate(ctx: AstContext): Ast?

    companion object {

        @JvmStatic
        fun renderChild(ast: Ast, precedence: Int, builder: AbstractSqlBuilder<*>) {
            if (ast is ExpressionImplementor<*> && ast.precedence() <= precedence) {
                ast.renderTo(builder)
            } else {
                builder.sql("(").space('\n')
                ast.renderTo(builder)
                builder.space('\n').sql(")")
            }
        }

        @JvmStatic
        protected fun hasVirtualPredicate(expression: Any?): Boolean =
            (expression is Ast && expression.hasVirtualPredicate()) ||
                (expression is MutableStatementImplementor && expression.hasVirtualPredicate())

        @JvmStatic
        protected fun hasVirtualPredicate(expressions: Collection<*>): Boolean =
            expressions.any { hasVirtualPredicate(it) }

        @JvmStatic
        protected fun <T> hasVirtualPredicate(expressions: Array<T>): Boolean =
            expressions.any { hasVirtualPredicate(it) }
    }
}
