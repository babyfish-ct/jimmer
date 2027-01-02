package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import java.util.Collections

internal class CteTableDependencies(
    private val declarationMap: Map<AbstractMutableStatementImpl, List<CteTableDeclaration>>,
    private val aliasRootTables: List<RealTable>
) {

    fun declarations(statement: AbstractMutableStatementImpl): List<CteTableDeclaration> =
        declarationMap[statement] ?: Collections.emptyList()

    fun aliasRootTables(): List<RealTable> = aliasRootTables

    companion object {

        @JvmField
        val EMPTY: CteTableDependencies = CteTableDependencies(
            Collections.emptyMap(),
            Collections.emptyList()
        )
    }
}
