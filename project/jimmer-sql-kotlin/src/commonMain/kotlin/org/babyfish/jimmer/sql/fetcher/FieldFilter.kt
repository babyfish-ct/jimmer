package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.sql.ast.table.Table

fun interface FieldFilter<T : Table<*>> {

    fun apply(args: FieldFilterArgs<T>)
}
