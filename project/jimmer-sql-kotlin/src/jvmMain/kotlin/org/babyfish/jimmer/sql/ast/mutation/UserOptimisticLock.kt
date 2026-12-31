package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.sql.ast.table.Table

/**
 * @deprecated Use [UpdateCondition].
 */
@Deprecated("Use UpdateCondition")
@FunctionalInterface
fun interface UserOptimisticLock<E, T : Table<E>> : UpdateCondition<E, T>
