package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface TableLikeImplementor<E> : TableLike<E> {

    val parent: TableLikeImplementor<*>?

    val weakJoinHandle: WeakJoinHandle?

    val joinType: JoinType

    fun realTable(ctx: AstContext): RealTable =
        realTable(ctx.joinTypeMergeScope)

    fun realTable(ctx: QueryRenderContext): RealTable {
        val realTable = realTable(ctx.getAstContext().joinTypeMergeScope)
        ctx.applyAliases(realTable)
        ctx.getTableAliasScope()!!.ensureAlias(realTable)
        return realTable
    }

    fun realTableForAnalysis(ctx: QueryRenderContext): RealTable =
        realTable(ctx.getAstContext().joinTypeMergeScope)

    fun realTableForRender(builder: AbstractSqlBuilder<*>): RealTable {
        val queryRenderContext = builder.queryRenderContext
        if (queryRenderContext != null) {
            return realTable(queryRenderContext)
        }
        val astContext = builder.astContext
        return if (astContext != null) {
            realTable(astContext)
        } else {
            realTable(null)
        }
    }

    fun realTable(scope: JoinTypeMergeScope?): RealTable

    fun accept(visitor: AstVisitor)

    fun renderTo(builder: AbstractSqlBuilder<*>)

    val statement: AbstractMutableStatementImpl

    fun hasBaseTable(): Boolean

    val size: Int

    val order: Long
}
