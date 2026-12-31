package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.runtime.SqlBuilder

/**
 * Internal bridge that lets mutation statements reuse the normal base-query analysis.
 */
object MutationQueryAnalyzer {

    @JvmStatic
    fun apply(
        builder: SqlBuilder,
        mutation: TypedQueryImplementor,
        source: TypedBaseQueryImplementor<*>
    ) {
        val astContext = builder.astContext
        val analyzer = QueryAnalyzer(astContext, mutation)
        val queries = ArrayList<ConfigurableBaseQueryImpl<*>>()
        source.collectConfigurableQueries(queries)
        // Join requirements must be analyzed after virtual predicates have been resolved.
        // Do this per branch because a merged query can contain both frozen and mutable branches.
        for (query in queries) {
            val mutableQuery = query.mutableQuery
            if (!mutableQuery.isFrozen) {
                query.applyVirtualPredicates(astContext)
            }
        }
        val sourceContext = source.firstConfigurableQuery().mutableQuery.context
        source.applyGlobalFilters(
            astContext,
            sourceContext?.filterLevel ?: FilterLevel.DEFAULT,
            analyzer.analyzeJoinRequirements()
        )
        builder.setQueryAnalysis(analyzer.analyze())
    }
}
