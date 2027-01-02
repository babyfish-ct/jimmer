package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.ast.table.Table

interface RootTableResolver {

    fun <E> resolveRootTable(table: Table<E>): TableImplementor<E>
}
