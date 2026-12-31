package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.table.Table

@FunctionalInterface
fun interface SaveAssignmentExpression<E, T : Table<E>, V> {

    /**
     * @param target The existing database row; joins are not supported
     * @param values Factory for scalar values of the saved object
     * @return The value assigned to the already selected update target
     */
    fun value(target: T, values: ValueExpressionFactory<E>): Expression<V>
}
