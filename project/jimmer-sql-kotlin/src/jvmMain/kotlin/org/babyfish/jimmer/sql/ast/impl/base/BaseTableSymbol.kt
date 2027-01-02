package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.query.ConfigurableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface BaseTableSymbol : BaseTable {

    val query: ConfigurableBaseQueryImpl<*>

    val selections: List<Selection<*>>

    val selectionLayout: BaseTableSelectionLayout?

    val baseTableFactory: BaseTableFactory<*, *>?

    val parent: TableLike<*>?

    val weakJoinHandle: WeakJoinHandle?

    val joinType: JoinType

    val isCte: Boolean

    val isRecursiveCte: Boolean

    val recursive: BaseTableSymbol?
}
