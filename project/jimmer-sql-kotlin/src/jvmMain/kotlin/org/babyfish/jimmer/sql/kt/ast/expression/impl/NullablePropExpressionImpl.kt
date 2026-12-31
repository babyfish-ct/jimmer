@file:Suppress("INCONSISTENT_TYPE_PARAMETER_VALUES")
package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.kt.ast.expression.KNullablePropExpression
import org.babyfish.jimmer.sql.meta.EmbeddedColumns
import org.babyfish.jimmer.sql.meta.MetadataStrategy

internal open class NullablePropExpressionImpl<T: Any>(
    internal var javaPropExpression: PropExpressionImpl<T>
) : AbstractKExpression<T>(), KNullablePropExpression<T>, PropExpressionImplementor<T> {

    override val type: Class<T> =
        javaPropExpression.type

    override val path: String?
        get() = javaPropExpression.path

    override fun precedence(): Int =
        javaPropExpression.precedence()

    override fun accept(visitor: AstVisitor) {
        javaPropExpression.accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        javaPropExpression.renderTo(builder)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
        javaPropExpression.renderTo(builder, ignoreBrackets)
    }

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(javaPropExpression)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast? {
        javaPropExpression = ctx.resolveVirtualPredicate(javaPropExpression)
        return this
    }

    override val table: Table<*>
        get() = javaPropExpression.table

    override val prop: ImmutableProp
        get() = javaPropExpression.prop

    override val deepestProp: ImmutableProp
        get() = javaPropExpression.deepestProp

    override val base: PropExpressionImpl.EmbeddedImpl<*>?
        get() = javaPropExpression.base

    override val isRawId: Boolean
        get() = javaPropExpression.isRawId

    override fun getPartial(strategy: MetadataStrategy): EmbeddedColumns.Partial? =
        javaPropExpression.getPartial(strategy)

    override fun unwrap(): PropExpressionImpl<T> =
        javaPropExpression

    override val isNullable: Boolean
        get() = true

    override fun equals(other: Any?): Boolean =
        javaPropExpression == other

    override fun hashCode(): Int =
        javaPropExpression.hashCode()

    override fun toString(): String =
        javaPropExpression.toString()
}
