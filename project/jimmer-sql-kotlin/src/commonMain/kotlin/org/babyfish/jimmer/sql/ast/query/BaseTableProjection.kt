package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory

interface BaseTableProjection<B : BaseTable> {

    val selections: List<Selection<*>>

    val baseTableFactory: BaseTableFactory<B, B>
}
