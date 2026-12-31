@file:Suppress("INCONSISTENT_TYPE_PARAMETER_VALUES")
package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.kt.ast.query.KTypedSubQuery

internal class ExistsPredicate(
    private val negative: Boolean,
    private var subQuery: KTypedSubQuery<*>
): AbstractKPredicate() {

    override fun not(): AbstractKPredicate =
        ExistsPredicate(!negative, subQuery)

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (subQuery as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql(if (negative) "not exists" else "exists")
        (subQuery as Ast).renderTo(builder)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(subQuery)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
        subQuery = ctx.resolveVirtualPredicate(subQuery)
        return this
    }
}