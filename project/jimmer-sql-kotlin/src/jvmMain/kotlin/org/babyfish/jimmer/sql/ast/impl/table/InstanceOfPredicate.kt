package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.impl.AbstractPredicate
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table

class InstanceOfPredicate(
    private val table: Table<*>,
    private val targetType: ImmutableType
) : AbstractPredicate() {

    override fun accept(visitor: AstVisitor) {
        (TableProxies.resolve(table, visitor.astContext).instanceOf(targetType) as Ast)
            .accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        (TableProxies.resolve(table, builder.astContext!!).instanceOf(targetType) as Ast)
            .renderTo(builder)
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun precedence(): Int = ExpressionPrecedences.COMPARISON
}
