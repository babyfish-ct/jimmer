package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExportSelection
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExports
import org.babyfish.jimmer.sql.ast.impl.base.BaseSelectionAliasRender
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.TableAliases
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery

class QueryAnalysis internal constructor(
    private val joinRequirements: JoinRequirements,
    private val tableUsages: TableUsages,
    private val joinedTypeBranchTableUsages: JoinedTypeBranchTableUsages,
    private val tableAliases: TableAliases,
    private val baseQueryExports: BaseQueryExports,
    private val cteTableDependencies: CteTableDependencies
) {

    fun getBaseQueryExportSelection(baseTableOwner: BaseTableOwner?): BaseQueryExportSelection? {
        return baseQueryExports.exportSelection(baseTableOwner)
    }

    fun getBaseSelectionRender(query: ConfigurableBaseQuery<*>): BaseSelectionAliasRender? {
        return baseQueryExports.baseSelectionRender(query)
    }

    fun getRequiredJoinType(table: TableImplementor<*>): JoinType? {
        return joinRequirements.get(table)
    }

    fun isJoinedTypeBranchTableRequired(table: TableImplementor<*>, stageType: ImmutableType): Boolean {
        return joinedTypeBranchTableUsages.isRequired(table, stageType)
    }

    fun getJoinedTypeBranchTableTypes(table: TableImplementor<*>): Set<ImmutableType> {
        return joinedTypeBranchTableUsages.stageTypes(table)
    }

    fun getTableAliases(): TableAliases {
        return tableAliases
    }

    internal fun getCteTableDeclarations(statement: AbstractMutableStatementImpl): List<CteTableDeclaration> {
        return cteTableDependencies.declarations(statement)
    }

    fun applyTo(astContext: AstContext) {
        if (tableAliases === TableAliases.EMPTY) {
            return
        }
        tableUsages.applyUsedStatesTo(astContext)
        tableUsages.bindAliases(astContext, tableAliases)
    }
}
