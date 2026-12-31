package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.Table

@FunctionalInterface
fun interface UpdateCondition<E, T : Table<E>> {

    fun predicate(table: T, values: ValueExpressionFactory<E>): Predicate?
}
