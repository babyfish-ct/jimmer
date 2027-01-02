package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

open class NullExpression<T>(
    override val type: Class<T>
) : AbstractExpression<T>() {

    override fun accept(visitor: AstVisitor) {}

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sql("null")
    }

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun precedence(): Int = 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as NullExpression<*>
        return type == other.type
    }

    override fun hashCode(): Int =
        Objects.hash(type)
}
