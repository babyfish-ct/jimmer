package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.sql.ast.query.Sortable
import org.babyfish.jimmer.sql.ast.query.SubQueryProvider
import org.babyfish.jimmer.sql.ast.table.Table

interface FieldFilterArgs<T : Table<*>> : Sortable, SubQueryProvider {

    fun getTable(): T

    fun <K> getKey(): K

    fun <K> getKeys(): Collection<K>
}
