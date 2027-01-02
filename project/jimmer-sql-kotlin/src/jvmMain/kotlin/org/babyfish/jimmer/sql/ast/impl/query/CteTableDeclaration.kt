package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.table.RealTable

internal class CteTableDeclaration(
    val table: RealTable,
    val symbol: BaseTableSymbol,
    val isRecursive: Boolean
)
