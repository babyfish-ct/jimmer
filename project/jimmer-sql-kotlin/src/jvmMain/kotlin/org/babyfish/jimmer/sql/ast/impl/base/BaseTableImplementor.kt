package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.query.TypedBaseQueryImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.table.BaseTable

interface BaseTableImplementor : BaseTable, TableLikeImplementor<Any> {

    override val parent: TableLikeImplementor<*>?

    val selections: List<Selection<*>>

    val query: TypedBaseQueryImplementor<*>

    fun toSymbol(): BaseTableSymbol

    val recursive: BaseTableImplementor?

    val isCte: Boolean

    val isRecursiveCte: Boolean
}
