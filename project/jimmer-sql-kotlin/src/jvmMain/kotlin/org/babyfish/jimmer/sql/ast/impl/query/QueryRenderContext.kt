package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExportSelection
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryReadSupport
import org.babyfish.jimmer.sql.ast.impl.base.BaseSelectionAliasRender
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableAliasScope
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery

class QueryRenderContext private constructor(
    private val astContext: AstContext,
    private val analysis: QueryAnalysis
) {

    private val baseQueryReadSupport: BaseQueryReadSupport = BaseQueryReadSupport(this)

    fun getAstContext(): AstContext {
        return astContext
    }

    fun getBaseQueryReadSupport(): BaseQueryReadSupport {
        return baseQueryReadSupport
    }

    fun getAnalysis(): QueryAnalysis {
        return analysis
    }

    fun getTableAliasScope(): TableAliasScope? {
        return astContext.tableAliasScope
    }

    fun getBaseSelectionRender(query: ConfigurableBaseQuery<*>): BaseSelectionAliasRender? {
        return analysis.getBaseSelectionRender(query)
    }

    fun getRequiredJoinType(table: TableImplementor<*>): JoinType? {
        return analysis.getRequiredJoinType(table)
    }

    fun isJoinedTypeBranchTableRequired(table: TableImplementor<*>, stageType: ImmutableType): Boolean {
        return analysis.isJoinedTypeBranchTableRequired(table, stageType)
    }

    fun getJoinedTypeBranchTableTypes(table: TableImplementor<*>): Set<ImmutableType> {
        return analysis.getJoinedTypeBranchTableTypes(table)
    }

    fun getBaseQueryExportSelection(baseTableOwner: BaseTableOwner?): BaseQueryExportSelection? {
        return analysis.getBaseQueryExportSelection(baseTableOwner)
    }

    internal fun getCteTableDeclarations(statement: AbstractMutableStatementImpl): List<CteTableDeclaration> {
        return analysis.getCteTableDeclarations(statement)
    }

    fun applyAliases(table: RealTable) {
        val aliasScope = getTableAliasScope()
        if (aliasScope != null) {
            aliasScope.applyAliases(table, analysis.getTableAliases())
        }
    }

    companion object {

        @JvmStatic
        fun forAnalysis(astContext: AstContext, analysis: QueryAnalysis): QueryRenderContext {
            return QueryRenderContext(astContext, analysis)
        }

        @JvmStatic
        fun forRender(astContext: AstContext, analysis: QueryAnalysis): QueryRenderContext {
            analysis.applyTo(astContext)
            return QueryRenderContext(astContext, analysis)
        }
    }
}
