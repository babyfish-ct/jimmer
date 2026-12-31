package org.babyfish.jimmer.sql.ast.impl.table

fun interface TableAliasAllocator {

    fun allocateTableAlias(owner: TableLikeImplementor<*>): String
}
