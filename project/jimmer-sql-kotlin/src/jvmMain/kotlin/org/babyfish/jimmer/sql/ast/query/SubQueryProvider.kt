package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy

actual interface SubQueryProvider {

    fun createSubQuery(table: TableProxy<*>): MutableSubQuery

    fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery
}
