package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import java.util.Objects

/**
 * Property identity is independent of API wrappers and nullability views.
 * Base-query exports also retain their query and projection position.
 */
object PropExpressionEquality {

    @JvmStatic
    fun equals(expression: PropExpressionImplementor<*>, other: Any?): Boolean {
        if (expression === other) {
            return true
        }
        if (other !is PropExpressionImplementor<*>) {
            return false
        }
        return expression.table == other.table &&
            expression.prop == other.prop &&
            expression.path == other.path &&
            BaseTableOwner.of(expression) == BaseTableOwner.of(other)
    }

    @JvmStatic
    fun hashCode(expression: PropExpressionImplementor<*>): Int =
        Objects.hash(
            expression.table,
            expression.prop,
            expression.path,
            BaseTableOwner.of(expression)
        )
}
