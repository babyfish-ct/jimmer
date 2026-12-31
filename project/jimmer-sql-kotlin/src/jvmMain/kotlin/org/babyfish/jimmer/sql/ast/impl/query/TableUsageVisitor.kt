package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import org.babyfish.jimmer.sql.fetcher.impl.JoinFetchFieldVisitor

abstract class TableUsageVisitor : AstVisitor {

    constructor(ctx: AstContext) : super(ctx)

    constructor(ctx: AstContext, queryAnalysis: QueryAnalysis) : super(ctx, queryAnalysis)

    override fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
        val implementor = table.tableLikeImplementor
        if (implementor is BaseTableImplementor) {
            implementor.realTable(astContext).use(this)
        } else if (implementor is TableImplementor<*>) {
            if (prop == null) {
                if (implementor.immutableType.selectableProps.size > 1) {
                    use(table)
                }
            } else if (prop.isId && (
                    rawId || TableUtils.isRawIdAllowed(implementor, astContext.sqlClient)
                    )
            ) {
                useTableId(table)
                useColumnSource(table.parent)
            } else {
                use(table)
            }
            val owner = implementor.baseTableOwner
            if (owner != null) {
                visitBaseTableReference(owner, table, prop, rawId)
                val baseTableImplementor = astContext.resolveBaseTable(owner.baseTable)!!
                use(realTable(baseTableImplementor))
            }
        }
    }

    override fun visitTableFetcher(table: RealTable, fetcher: Fetcher<*>) {
        val implementor = table.tableLikeImplementor
        if (implementor is TableImplementor<*>) {
            UseJoinFetcherVisitor(astContext, implementor).visit(fetcher)
        }
    }

    override fun visitStatement(statement: AbstractMutableStatementImpl) {
        val tableLikeImplementor = astContext.statement?.tableLikeImplementor
        if (tableLikeImplementor == null) {
            return
        }
        val table = realTable(tableLikeImplementor)
        addRootTable(table)
        table.use(this)
    }

    protected abstract fun addRootTable(table: RealTable)

    protected abstract fun useTableId(table: RealTable)

    protected abstract fun useTable(table: RealTable)

    protected open fun visitBaseTableReference(
        owner: BaseTableOwner,
        table: RealTable,
        prop: ImmutableProp?,
        rawId: Boolean
    ) {
    }

    protected fun realTable(tableLikeImplementor: TableLikeImplementor<*>): RealTable {
        return realTableForAnalysis(tableLikeImplementor)
    }

    protected fun use(table: RealTable?) {
        if (table != null) {
            useTable(table)
            useParent(table)
        }
    }

    private fun useParent(table: RealTable) {
        val parent = table.parent ?: return
        if (parent.isOptimizableBridgeTo(table, astContext)) {
            useTableId(parent)
            use(parent.parent)
        } else {
            use(parent)
        }
    }

    private fun useColumnSource(table: RealTable?) {
        if (table == null) {
            return
        }
        if (table.isMappedIdColumnSource(astContext)) {
            useTableId(table)
            useColumnSource(table.parent)
        } else {
            use(table)
        }
    }

    private inner class UseJoinFetcherVisitor(
        private val ctx: AstContext,
        tableImplementor: TableImplementor<*>
    ) : JoinFetchFieldVisitor(ctx.sqlClient) {

        private var tableImplementor: TableImplementor<*> = tableImplementor

        override fun enter(field: Field): Any? {
            val oldTableImplementor = this.tableImplementor
            val newTableImplementor =
                oldTableImplementor.joinFetchImplementor(field.prop, oldTableImplementor.baseTableOwner)
            val realTable = newTableImplementor.realTable(ctx)
            if (isIdOnlyJoinFetch(field)) {
                useTableId(realTable)
            } else {
                useTable(realTable)
            }
            this.tableImplementor = newTableImplementor
            return oldTableImplementor
        }

        override fun leave(field: Field, enterValue: Any?) {
            this.tableImplementor = enterValue as TableImplementor<*>
        }

        override fun shouldVisitTypeBranch(branchType: ImmutableType, fetcher: Fetcher<*>): Boolean {
            return JoinFetchFieldVisitor.hasTableFields(fetcher, ctx.sqlClient, true)
        }

        override fun enterTypeBranch(branchType: ImmutableType): Any? {
            val oldTableImplementor = this.tableImplementor
            val newTableImplementor =
                oldTableImplementor.treatAsImplementor<Any>(branchType, JoinType.LEFT)
            useTable(newTableImplementor.realTable(ctx))
            this.tableImplementor = newTableImplementor
            return oldTableImplementor
        }

        override fun leaveTypeBranch(branchType: ImmutableType, enterValue: Any?) {
            this.tableImplementor = enterValue as TableImplementor<*>
        }

        private fun isIdOnlyJoinFetch(field: Field): Boolean {
            if (field.filter != null || field.recursionStrategy != null) {
                return false
            }
            if (ctx.sqlClient.filters.getTargetFilter(field.prop) != null) {
                return false
            }
            val childFetcher = field.childFetcher
            return childFetcher != null && isIdOnlyFetcher(childFetcher)
        }

        private fun isIdOnlyFetcher(fetcher: Fetcher<*>): Boolean {
            if (fetcher is FetcherImplementor<*> &&
                fetcher.__getTypeBranchFetcherMap().isNotEmpty()
            ) {
                return false
            }
            for (field in fetcher.fieldMap.values) {
                val prop = field.prop
                if (prop.isId) {
                    continue
                }
                if (!prop.isMappedId ||
                    !prop.isAssociation(TargetLevel.PERSISTENT) ||
                    prop.isReferenceList(TargetLevel.PERSISTENT) ||
                    !isIdOnlyJoinFetch(field)
                ) {
                    return false
                }
            }
            return true
        }
    }
}
