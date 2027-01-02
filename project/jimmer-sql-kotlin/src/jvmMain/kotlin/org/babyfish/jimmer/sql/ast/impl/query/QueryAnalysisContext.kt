package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

class QueryAnalysisContext(private val astContext: AstContext) {

    val sqlClient: JSqlClientImplementor
        get() = astContext.sqlClient

    val metadataStrategy: MetadataStrategy
        get() = astContext.sqlClient.metadataStrategy

    fun pushStatement(statement: AbstractMutableStatementImpl) {
        astContext.pushStatement(statement)
    }

    fun popStatement() {
        astContext.popStatement()
    }

    val statement: AbstractMutableStatementImpl?
        get() = astContext.statement

    fun resolve(table: Table<*>): TableImplementor<*> {
        return TableProxies.resolve(table, astContext)
    }

    fun resolve(owner: BaseTableOwner, table: Table<*>): TableImplementor<*>? {
        val resolved = arrayOfNulls<TableImplementor<*>>(1)
        owner.visitOwnerStatementChain(astContext) { resolved[0] = resolve(table) }
        return resolved[0]
    }

    fun resolveBaseTable(baseTable: BaseTableSymbol): BaseTableImplementor? {
        return astContext.resolveBaseTable(baseTable)
    }

    fun realTable(tableLikeImplementor: TableLikeImplementor<*>): RealTable {
        return tableLikeImplementor.realTable(astContext)
    }
}
