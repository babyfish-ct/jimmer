package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

fun interface KWeakJoinImplementor<S, T> {

    fun on(source: TableLike<S>, target: TableLike<T>, statement: AbstractMutableStatementImpl): Predicate
}
