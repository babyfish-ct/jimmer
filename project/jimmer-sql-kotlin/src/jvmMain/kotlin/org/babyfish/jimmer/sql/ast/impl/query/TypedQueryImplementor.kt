package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.TupleCreator

interface TypedQueryImplementor : Ast {

    fun getSelections(): List<Selection<*>>

    fun getTupleCreator(): TupleCreator<*>? = null

    fun getJdbcOptions(): JdbcOptions = JdbcOptions.EMPTY

    fun getSqlClient(): JSqlClientImplementor

    fun collectSelectionJoinRequirements(collector: SelectionJoinRequirementCollector) {
    }

    fun renderAsMergedOperand(builder: AbstractSqlBuilder<*>, leading: Boolean) {
        builder.sql("(")
        renderTo(builder)
        builder.sql(")")
    }

    fun requiresSubQueryInMergedOperand(builder: AbstractSqlBuilder<*>): Boolean = false

    interface SelectionJoinRequirementCollector {

        fun analysisContext(): QueryAnalysisContext

        fun require(table: Table<*>)
    }
}
