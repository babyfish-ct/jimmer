package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.JoinTypeMergeScope
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Arrays
import java.util.function.BiFunction

abstract class CompositePredicate(
    @JvmField val predicates: Array<Predicate>
) : AbstractPredicate() {

    override fun accept(visitor: AstVisitor) {
        for (predicate in predicates) {
            (predicate as Ast).accept(visitor)
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.enter(scopeType())
        for (predicate in predicates) {
            builder.separator()
            renderChild(predicate as Ast, builder)
        }
        builder.leave()
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(predicates)

    fun onResolveVirtualPredicate(
        ctx: AstContext,
        op: VirtualPredicate.Op,
        creator: BiFunction<Boolean, Array<Predicate>, Ast>
    ): Ast {
        ctx.pushVirtualPredicateContext(op)
        try {
            return creator.apply(false, ctx.resolveVirtualPredicates(predicates))
        } finally {
            ctx.popVirtualPredicateContext()
        }
    }

    protected abstract fun scopeType(): AbstractSqlBuilder.ScopeType

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as CompositePredicate
        return Arrays.equals(predicates, other.predicates)
    }

    override fun hashCode(): Int =
        Arrays.hashCode(predicates)

    class And(
        hasVirtualPredicate: Boolean,
        predicates: Array<Predicate>
    ) : CompositePredicate(predicates) {

        override fun scopeType(): AbstractSqlBuilder.ScopeType = AbstractSqlBuilder.ScopeType.AND

        override fun precedence(): Int = ExpressionPrecedences.AND

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            onResolveVirtualPredicate(ctx, VirtualPredicate.Op.AND) { _, arr -> And(false, arr) }
    }

    class Or(
        hasVirtualPredicate: Boolean,
        predicates: Array<Predicate>
    ) : CompositePredicate(predicates) {

        private val scopes: Array<JoinTypeMergeScope> =
            Array(predicates.size) { JoinTypeMergeScope() }

        override fun scopeType(): AbstractSqlBuilder.ScopeType = AbstractSqlBuilder.ScopeType.OR

        override fun precedence(): Int = ExpressionPrecedences.OR

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast =
            onResolveVirtualPredicate(ctx, VirtualPredicate.Op.OR) { _, arr -> Or(false, arr) }

        override fun accept(visitor: AstVisitor) {
            val size = predicates.size
            for (i in 0 until size) {
                visitor.astContext.pushJoinTypeMergeScope(scopes[i])
                (predicates[i] as Ast).accept(visitor)
                visitor.astContext.popJoinTypeMergeScope()
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            val astContext = builder.astContext
            if (astContext != null) {
                builder.enter(scopeType())
                val size = predicates.size
                for (i in 0 until size) {
                    builder.separator()
                    astContext.pushJoinTypeMergeScope(scopes[i])
                    renderChild(predicates[i] as Ast, builder)
                    astContext.popJoinTypeMergeScope()
                }
                builder.leave()
            } else {
                super.renderTo(builder)
            }
        }
    }

    companion object {

        private val EMPTY_PREDICATE_ARR: Array<Predicate> = emptyArray()

        @JvmStatic
        fun and(vararg predicates: Predicate?): Predicate? =
            composite(predicates) { hasVirtualPredicate, arr -> And(hasVirtualPredicate, arr) }

        @JvmStatic
        fun or(vararg predicates: Predicate?): Predicate? =
            composite(predicates) { hasVirtualPredicate, arr -> Or(hasVirtualPredicate, arr) }

        private fun composite(
            predicates: Array<out Predicate?>,
            creator: (Boolean, Array<Predicate>) -> Predicate
        ): Predicate? {
            var hasVirtualPredicate = false
            var arr: Array<Predicate>
            if (predicates.any { it == null }) {
                val list = ArrayList<Predicate>(predicates.size - 1)
                for (p2 in predicates) {
                    if (p2 != null) {
                        if ((p2 as Ast).hasVirtualPredicate()) {
                            hasVirtualPredicate = true
                        }
                        list.add(p2)
                    }
                }
                arr = list.toTypedArray()
            } else {
                for (p in predicates) {
                    if ((p as Ast).hasVirtualPredicate()) {
                        hasVirtualPredicate = true
                    }
                }
                @Suppress("UNCHECKED_CAST")
                arr = predicates as Array<Predicate>
            }
            if (arr.isEmpty()) {
                return null
            }
            if (arr.size == 1) {
                return arr[0]
            }
            return creator(hasVirtualPredicate, arr)
        }
    }
}
