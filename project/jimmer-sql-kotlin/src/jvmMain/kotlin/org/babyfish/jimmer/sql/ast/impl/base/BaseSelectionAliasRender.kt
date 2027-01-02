package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.runtime.SqlBuilder

interface BaseSelectionAliasRender {

    fun render(index: Int, selection: Selection<*>, builder: SqlBuilder)

    fun renderCteColumns(realTable: RealTable, builder: SqlBuilder)
}
