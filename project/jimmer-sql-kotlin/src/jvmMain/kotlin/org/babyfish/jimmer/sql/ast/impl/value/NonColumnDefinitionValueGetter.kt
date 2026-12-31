package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

open class NonColumnDefinitionValueGetter(
    sqlClient: JSqlClientImplementor,
    private val expression: ExpressionImplementor<*>
) : AbstractValueGetter(sqlClient, expression) {

    override fun getRaw(value: Any?): Any? = value

    override val valueProp: ImmutableProp?
        get() = null

    override val columnName: String?
        get() = null

    override val isForeignKey: Boolean
        get() = false

    override val isNullable: Boolean
        get() = true

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val ast = expression as Ast
        ast.renderTo(builder)
    }

    override fun hashCode(): Int = expression.hashCode()

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is NonColumnDefinitionValueGetter) {
            return false
        }
        return expression == obj.expression
    }

    override fun toString(): String = expression.toString()
}
