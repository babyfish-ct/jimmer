@file:Suppress("INCONSISTENT_TYPE_PARAMETER_VALUES")
package org.babyfish.jimmer.sql.kt.ast.expression.impl

import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression

internal abstract class RightExpression(
    private var raw: KExpression<String>,
    private var length: KNonNullExpression<Int>
) : AbstractKExpression<String>() {

    override fun determineHasVirtualPredicate(): Boolean =
        hasVirtualPredicate(raw) ||
            hasVirtualPredicate(length)

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast? {
        raw = ctx.resolveVirtualPredicate(raw)
        length = ctx.resolveVirtualPredicate(length)
        return this
    }

    override val type: Class<String> = String::class.java

    override fun precedence(): Int = 0

    override fun accept(visitor: AstVisitor) {
        (raw as Ast).accept(visitor)
        (length as Ast).accept(visitor)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.sqlClient().dialect.renderRight(
            builder,
            precedence(),
            raw as Ast,
            length as Ast
        )
    }

    class NonNull(
        raw: KExpression<String>,
        length: KNonNullExpression<Int>
    ) : RightExpression(raw, length), KNonNullExpression<String>

    class Nullable(
        raw: KExpression<String>,
        length: KNonNullExpression<Int>
    ) : RightExpression(raw, length), KNullableExpression<String>
}