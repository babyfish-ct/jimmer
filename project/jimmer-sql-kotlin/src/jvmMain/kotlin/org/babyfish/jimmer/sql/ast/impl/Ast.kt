package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor

interface Ast {

    fun accept(visitor: AstVisitor)

    fun renderTo(builder: AbstractSqlBuilder<*>)

    fun hasVirtualPredicate(): Boolean

    fun resolveVirtualPredicate(ctx: AstContext): Ast?

    companion object {

        @JvmStatic
        fun from(selection: Selection<*>, resolver: RootTableResolver): Ast {
            if (selection is Table<*>) {
                return TableProxies.resolve(selection, resolver)
            }
            return AbstractTypedEmbeddedPropExpression.unwrap<Ast>(selection)
        }

        @JvmStatic
        fun of(expr: Expression<*>): Ast {
            if (expr is PropExpressionImplementor<*>) {
                return expr.unwrap() as Ast
            }
            return expr as Ast
        }
    }
}
