package org.babyfish.jimmer.sql.filter

import org.babyfish.jimmer.sql.ast.query.Sortable
import org.babyfish.jimmer.sql.ast.query.SubQueryProvider
import org.babyfish.jimmer.sql.ast.table.Props

interface FilterArgs<P : Props> : Sortable, SubQueryProvider {

    fun getTable(): P
}
