package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExportCollectorSelection
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExports
import org.babyfish.jimmer.sql.ast.impl.base.BaseQueryExportsCollector
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.TableAliases
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.table.Table
import java.util.Collections
import java.util.IdentityHashMap

internal class QueryAnalyzer private constructor(
    private val astContext: AstContext,
    private val ast: TypedQueryImplementor,
    private val materializeAliases: Boolean
) : TypedQueryImplementor.SelectionJoinRequirementCollector {

    val analysisContext: QueryAnalysisContext = QueryAnalysisContext(astContext)

    private val baseQueryExportsCollector: BaseQueryExportsCollector =
        BaseQueryExportsCollector(analysisContext)

    private val joinRequirements: JoinRequirements = JoinRequirements()

    private var baseQueryExportUsages: BaseQueryExportUsages = BaseQueryExportUsages.EMPTY

    private var joinRequirementAnalysis: QueryAnalysis? = null

    constructor(astContext: AstContext, ast: TypedQueryImplementor) : this(astContext, ast, true)

    override fun analysisContext(): QueryAnalysisContext {
        return analysisContext
    }

    fun requireBaseQueryExportSelection(baseTableOwner: BaseTableOwner): BaseQueryExportCollectorSelection? {
        return baseQueryExportsCollector.exportSelection(baseTableOwner)
    }

    fun analyzeJoinRequirements(): QueryAnalysis {
        var analysis = joinRequirementAnalysis
        if (analysis == null) {
            collectJoinRequirements()
            analysis = analysisFor(joinRequirements)
            joinRequirementAnalysis = analysis
        }
        return analysis
    }

    fun analyze(): QueryAnalysis {
        val joinRequirementAnalysis = analyzeJoinRequirements()
        val tableUsageAnalysis = collectTableUsagesAndBaseExports(ast, joinRequirementAnalysis)
        val tableUsages = tableUsageAnalysis.tableUsages
        val joinedTypeBranchTableUsages = tableUsageAnalysis.joinedTypeBranchTableUsages
        val baseQueryExports = baseQueryExportsCollector.toExports(
            baseQueryExportUsages.canonicalBaseTableMap()
        )
        val cteTableDependencies = CteTableDependencyAnalyzer.analyze(
            tableUsageAnalysis.statements,
            tableUsages,
            astContext
        )
        val tableAliases =
            if (materializeAliases) {
                tableUsages.allocateAliases(cteTableDependencies)
            } else {
                TableAliases.EMPTY
            }
        return QueryAnalysis(
            joinRequirements,
            tableUsages,
            joinedTypeBranchTableUsages,
            tableAliases,
            baseQueryExports,
            cteTableDependencies
        )
    }

    private fun analysisFor(joinRequirements: JoinRequirements): QueryAnalysis {
        return QueryAnalysis(
            joinRequirements,
            TableUsages.EMPTY,
            JoinedTypeBranchTableUsages.EMPTY,
            TableAliases.EMPTY,
            BaseQueryExports.EMPTY,
            CteTableDependencies.EMPTY
        )
    }

    private fun collectJoinRequirements() {
        ast.collectSelectionJoinRequirements(this)
    }

    private fun collectTableUsagesAndBaseExports(
        ast: TypedQueryImplementor,
        joinRequirementAnalysis: QueryAnalysis
    ): TableUsageAnalysis {
        val statements = ArrayList<AbstractMutableStatementImpl>()
        val visitor = object : TableUsageCollector(astContext, joinRequirementAnalysis) {

            private var statementSet: MutableSet<AbstractMutableStatementImpl>? = null

            override fun visitStatement(statement: AbstractMutableStatementImpl) {
                super.visitStatement(statement)
                if (statements.isEmpty()) {
                    statements.add(statement)
                    return
                }
                var statementSet = this.statementSet
                if (statementSet == null) {
                    val firstStatement = statements[0]
                    if (firstStatement === statement) {
                        return
                    }
                    statementSet = Collections.newSetFromMap(
                        IdentityHashMap<AbstractMutableStatementImpl, Boolean>()
                    )
                    this.statementSet = statementSet
                    statementSet.add(firstStatement)
                }
                if (statementSet.add(statement)) {
                    statements.add(statement)
                }
            }
        }
        ast.accept(visitor)
        baseQueryExportUsages = visitor.toBaseQueryExportUsages()
        for (statement in statements) {
            analysisContext.pushStatement(statement)
            try {
                baseQueryExportsCollector.registerStatement(statement)
                BaseQueryExportAnalysis.analyze(statement, this)
                BaseQueryExportAnalysis.analyzeUsages(this)
            } finally {
                analysisContext.popStatement()
            }
        }
        return TableUsageAnalysis(
            visitor.toTableUsages(),
            visitor.toJoinedTypeBranchTableUsages(),
            statements
        )
    }

    override fun require(table: Table<*>) {
        val tableImplementor = analysisContext.resolve(table)
        if (tableImplementor.baseTableOwner == null) {
            return
        }
        val joinProp: ImmutableProp? = tableImplementor.joinProp
        if (joinProp != null && joinProp.isNullable) {
            joinRequirements.require(tableImplementor, JoinType.LEFT)
        }
    }

    fun isFullRowExportRequired(baseTableOwner: BaseTableOwner): Boolean {
        return baseQueryExportUsages.isFullRowExportRequired(baseTableOwner)
    }

    fun isExpressionExportRequired(baseTableOwner: BaseTableOwner): Boolean {
        return baseQueryExportUsages.isExpressionExportRequired(baseTableOwner)
    }

    fun tableReferenceUsages(baseTableOwner: BaseTableOwner): List<BaseQueryExportUsages.TableReferenceUsage> {
        return baseQueryExportUsages.tableReferenceUsages(baseTableOwner)
    }

    fun baseQueryExportOwners(): Set<BaseTableOwner> {
        return baseQueryExportUsages.owners()
    }

    private class TableUsageAnalysis(
        val tableUsages: TableUsages,
        val joinedTypeBranchTableUsages: JoinedTypeBranchTableUsages,
        val statements: List<AbstractMutableStatementImpl>
    )

    companion object {

        @JvmStatic
        fun analyze(astContext: AstContext, ast: TypedQueryImplementor): QueryAnalysis {
            return analyze(astContext, ast, true)
        }

        @JvmStatic
        fun analyze(
            astContext: AstContext,
            ast: TypedQueryImplementor,
            materializeAliases: Boolean
        ): QueryAnalysis {
            return QueryAnalyzer(astContext, ast, materializeAliases).analyze()
        }
    }
}
