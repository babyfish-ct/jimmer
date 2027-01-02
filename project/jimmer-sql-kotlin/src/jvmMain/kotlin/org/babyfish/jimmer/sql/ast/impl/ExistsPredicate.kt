package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableSubQueryImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import java.util.Objects

open class ExistsPredicate(
    private var subQuery: TypedSubQuery<*>,
    private val negative: Boolean
) : AbstractPredicate() {

    override fun not(): Predicate =
        ExistsPredicate(subQuery, !negative)

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (subQuery as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(if (negative) "not exists" else "exists")
        renderChild(subQuery as Ast, builder)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExistsPredicate) return false
        return negative == other.negative && subQuery == other.subQuery
    }

    override fun hashCode(): Int =
        Objects.hash(subQuery, negative)

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(subQuery)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        subQuery = ctx.resolveVirtualPredicate(subQuery)
        return this
    }

    companion object {

        @JvmStatic
        fun of(subQuery: MutableSubQuery, negative: Boolean): ExistsPredicate =
            ExistsPredicate(
                subQuery.select(Constants.number(1)),
                negative
            )

        @JvmStatic
        fun of(subQuery: TypedSubQuery<*>, negative: Boolean): ExistsPredicate {
            if (subQuery is ConfigurableSubQuery<*>) {
                return ExistsPredicate(
                    (subQuery as ConfigurableSubQueryImpl<*>).mutableQuery
                        .select(Constants.number(1)),
                    negative
                )
            }
            return ExistsPredicate(subQuery, negative)
        }
    }
}
