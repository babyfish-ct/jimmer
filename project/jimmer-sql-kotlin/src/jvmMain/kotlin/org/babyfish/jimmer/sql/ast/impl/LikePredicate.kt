package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Locale
import java.util.Objects

class LikePredicate private constructor(
    private var expression: StringExpression,
    private val pattern: String,
    private val insensitive: Boolean,
    private val negative: Boolean
) : AbstractPredicate() {

    override fun precedence(): Int = 0

    override fun not(): Predicate =
        LikePredicate(
            expression,
            pattern,
            insensitive,
            !negative
        )

    override fun accept(visitor: AstVisitor) {
        (expression as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val ignoreCaseLikeSupported = builder.sqlClient().dialect.isIgnoreCaseLikeSupported
        if (insensitive && !ignoreCaseLikeSupported) {
            builder.sql("lower(")
            renderChild(expression as Ast, builder)
            builder.sql(")")
        } else {
            renderChild(expression as Ast, builder)
        }
        if (insensitive && ignoreCaseLikeSupported) {
            builder.sql(if (negative) " not ilike " else " ilike ")
        } else {
            builder.sql(if (negative) " not like " else " like ")
        }
        builder.rawVariable(pattern)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(expression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        expression = ctx.resolveVirtualPredicate(expression)
        return this
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LikePredicate) return false
        return insensitive == other.insensitive &&
            negative == other.negative &&
            expression == other.expression &&
            pattern == other.pattern
    }

    override fun hashCode(): Int =
        Objects.hash(expression, pattern, insensitive, negative)

    companion object {

        @JvmStatic
        fun of(
            expression: StringExpression,
            pattern: String?,
            insensitive: Boolean,
            likeMode: LikeMode
        ): LikePredicate {
            var p = pattern ?: ""
            p = LikePattern.of(p, likeMode)
            if (insensitive) {
                p = p.lowercase(Locale.getDefault())
            }
            return LikePredicate(expression, p, insensitive, false)
        }
    }
}
