package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import java.util.Objects

abstract class SubQueryFunctionExpression<R> protected constructor(
    private var subQuery: TypedSubQuery<R>
) : AbstractExpression<R>() {

    protected abstract fun functionName(): String

    override val type: Class<R>
        get() = subQuery.type

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (subQuery as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(functionName())
        renderChild(subQuery as Ast, builder)
    }

    override fun equals(other: kotlin.Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as SubQueryFunctionExpression<*>
        return subQuery == other.subQuery
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(subQuery)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast? =
        ctx.resolveVirtualPredicate(subQuery) as Ast?

    override fun hashCode(): Int =
        Objects.hash(subQuery)

    class All<R>(subQuery: TypedSubQuery<R>) : SubQueryFunctionExpression<R>(subQuery) {

        override fun functionName(): String = "all"
    }

    class Any<R>(subQuery: TypedSubQuery<R>) : SubQueryFunctionExpression<R>(subQuery) {

        override fun functionName(): String = "any"
    }
}
