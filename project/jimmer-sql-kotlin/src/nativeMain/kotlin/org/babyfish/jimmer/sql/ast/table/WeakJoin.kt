package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

fun interface WeakJoin<ST : TableLike<*>, TT : TableLike<*>> {
    fun on(source: ST, target: TT): Predicate
}
