package org.babyfish.jimmer.sql.ast.impl.associated

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.*
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

open class VirtualPredicateMergedResult(
    private val parent: AbstractMutableStatementImpl,
    private val op: VirtualPredicate.Op
) : AbstractPredicate() {

    private val virtualPredicates: MutableList<VirtualPredicate> = ArrayList()

    private var finalPredicate: Predicate? = null

    fun merge(predicate: VirtualPredicate?) {
        if (predicate != null) {
            virtualPredicates.add(predicate)
        }
    }

    override fun accept(visitor: AstVisitor) {
        val ast = predicate() as Ast?
        if (ast != null) {
            ast.accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val ast = predicate() as Ast?
        if (ast != null) {
            ast.renderTo(builder)
        } else {
            builder.sql("1 = 1")
        }
    }

    override fun precedence(): Int =
        (predicate() as ExpressionImplementor<*>).precedence()

    private fun predicate(): Predicate? {
        var predicate = finalPredicate
        if (predicate == null) {
            predicate = virtualPredicates.get(0).toFinalPredicate(parent, virtualPredicates, op)
                ?: NIL_PREDICATE
            finalPredicate = predicate
        }
        return if (predicate === NIL_PREDICATE) null else predicate
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(predicate())

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
        ctx.resolveVirtualPredicate(predicate()) as Ast

    companion object {

        private val NIL_PREDICATE: Predicate = object : AbstractPredicate() {

            override fun determineHasVirtualPredicate(): Boolean =
                throw UnsupportedOperationException()

            override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
                throw UnsupportedOperationException()

            override fun accept(visitor: AstVisitor) {
                throw UnsupportedOperationException()
            }

            override fun renderTo(builder: AbstractSqlBuilder<*>) {
                throw UnsupportedOperationException()
            }

            override fun precedence(): Int =
                throw UnsupportedOperationException()
        }

        @JvmStatic
        fun removeEmptyResult(expressions: MutableList<*>) {
            val itr = expressions.iterator()
            while (itr.hasNext()) {
                var expression: Any? = itr.next()
                if (expression is PredicateWrapper) {
                    expression = expression.unwrap()
                }
                if (expression is VirtualPredicateMergedResult && expression.predicate() == null) {
                    itr.remove()
                }
            }
        }
    }
}
