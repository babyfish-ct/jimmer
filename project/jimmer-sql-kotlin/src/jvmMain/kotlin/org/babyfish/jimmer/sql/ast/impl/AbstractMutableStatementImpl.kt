package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.associated.VirtualPredicateMergedResult
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.query.*
import org.babyfish.jimmer.sql.ast.impl.table.*
import org.babyfish.jimmer.sql.ast.impl.util.ConcattedIterator
import org.babyfish.jimmer.sql.ast.impl.util.FlaternIterator
import org.babyfish.jimmer.sql.ast.impl.util.IdentityMap
import org.babyfish.jimmer.sql.ast.impl.util.IdentityPairSet
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.TypedSubQuery
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.impl.JoinFetchFieldVisitor
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.impl.FilterArgsImpl
import org.babyfish.jimmer.sql.filter.impl.FilterManager
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.Collections
import java.util.Objects

@Suppress("UNCHECKED_CAST")
private fun <T> unsafeNull(): T = null as T

abstract class AbstractMutableStatementImpl : FilterableImplementor, MutableStatementImplementor {

    private var _sqlClient: JSqlClientImplementor? = null

    private var _type: ImmutableType? = null

    private var _predicates: List<Predicate> = ArrayList()

    private var _table: TableLike<*>? = null

    private var _tableLikeImplementor: TableLikeImplementor<*>? = null

    private var _frozen: Boolean = false

    private var _modCount: Int = 0

    private val filterPredicates: IdentityMap<TableImplementor<*>, List<Predicate>> = IdentityMap()

    protected constructor(sqlClient: JSqlClientImplementor?) {
        this._sqlClient = Objects.requireNonNull(sqlClient, "sqlClient cannot be null")
        this._type = null
    }

    constructor(
        sqlClient: JSqlClientImplementor?,
        type: ImmutableType
    ) {
        if (!type.isEntity) {
            throw IllegalArgumentException("\"$type\" is not entity")
        }
        if (sqlClient != null && sqlClient.microServiceName != type.microServiceName) {
            throw IllegalArgumentException(
                "The sql client and entity type \"" +
                    type +
                    "\" do not belong to the same micro service: " +
                    "{sqlClient: \"" +
                    sqlClient.microServiceName +
                    "\", entity: \"" +
                    type.microServiceName +
                    "\"}"
            )
        }
        this._sqlClient = sqlClient
        this._type = type
    }

    protected constructor(
        sqlClient: JSqlClientImplementor?,
        table: TableLike<*>?
    ) {
        val nonNullSqlClient = Objects.requireNonNull(
            sqlClient,
            "sqlClient cannot be null"
        )!!
        this._sqlClient = nonNullSqlClient
        val baseTableOwner = BaseTableOwner.of(table)
        if (baseTableOwner != null) {
            this._table = table
            this._tableLikeImplementor = BaseTableImpl.of(baseTableOwner.baseTable, null, null)
            this._type = null
        } else if (table is TableProxy<*>) {
            if (table.__unwrap() != null) {
                throw IllegalArgumentException("table proxy cannot be wrapper")
            }
            if (table.__prop() != null) {
                throw IllegalArgumentException("table proxy must be root table")
            }
            if (nonNullSqlClient.microServiceName != table.immutableType.microServiceName) {
                throw IllegalArgumentException(
                    "The sql client and entity type \"" +
                        table.immutableType +
                        "\" do not belong to the same micro service: " +
                        "{sqlClient: \"" +
                        nonNullSqlClient.microServiceName +
                        "\", entity: \"" +
                        table.immutableType.microServiceName +
                        "\"}"
                )
            }
            this._table = table
            this._type = table.immutableType
        } else if (table is BaseTable) {
            this._table = table
            val rawBaseTable = BaseTableProxies.unwrap(table)
            this._tableLikeImplementor =
                BaseTableImpl.of(rawBaseTable as BaseTableSymbol, null, null)
            this._type = null
        } else {
            throw IllegalArgumentException(
                "table must be root table proxy or base table"
            )
        }
    }

    open val sqlClient: JSqlClientImplementor
        get() = _sqlClient!!

    internal fun getSqlClient(): JSqlClientImplementor = sqlClient

    @Suppress("UNCHECKED_CAST")
    open fun <T : TableLike<*>> getTable(): T {
        var table = _table
        if (table == null && _type == null) {
            return unsafeNull()
        }
        if (table == null) {
            val wrapped: Table<*> = TableProxies.wrap<Table<*>>(
                tableLikeImplementor as TableImplementor<*>
            )
            _table = wrapped
            table = wrapped
        }
        return table as T
    }

    internal val table: TableLike<*>?
        get() = getTable<TableLike<*>>()

    open val type: ImmutableType
        get() = _type ?: unsafeNull()

    open val tableLikeImplementor: TableLikeImplementor<*>?
        get() {
            var tableLikeImplementor = _tableLikeImplementor
            if (tableLikeImplementor == null && _table == null && _type == null) {
                return null
            }
            if (tableLikeImplementor == null) {
                if (_table is BaseTable) {
                    val rawBaseTable = BaseTableProxies.unwrap(_table as BaseTable)
                    _tableLikeImplementor =
                        BaseTableImpl.of(rawBaseTable as BaseTableSymbol, null, null)
                } else {
                    _tableLikeImplementor = TableImplementor.create(this, _type!!)
                    tableLikeImplementor = _tableLikeImplementor
                }
            }
            return tableLikeImplementor
        }

    internal fun getTableLikeImplementor(): TableLikeImplementor<*>? = tableLikeImplementor

    open val predicates: List<Predicate>
        get() = Collections.unmodifiableList(_predicates)

    protected open val groupExpressions: List<Expression<*>>
        get() = Collections.emptyList()

    protected open var havingPredicates: List<Predicate>
        get() = Collections.emptyList()
        set(value) {
        }

    protected open val orders: List<Order>
        get() = Collections.emptyList()

    fun unfrozenPredicates(): Iterable<Predicate> =
        object : Iterable<Predicate> {
            override fun iterator(): Iterator<Predicate> =
                ConcattedIterator.of(
                    _predicates.iterator(),
                    FlaternIterator(filterPredicates.iterator())
                )
        }

    open fun whereByFilter(tableImplementor: TableImplementor<*>, predicates: List<Predicate>) {
        filterPredicates.put(tableImplementor, predicates)
    }

    open fun getPredicate(astContext: AstContext): Predicate? {
        freeze(astContext)
        val ps = _predicates
        return if (ps.isEmpty()) null else ps[0]
    }

    open fun getFilterPredicate(
        tableImplementor: TableImplementor<*>,
        astContext: AstContext
    ): Predicate? {
        freeze(astContext)
        val ps = filterPredicates.get(tableImplementor)
        return if (ps == null || ps.isEmpty()) null else ps[0]
    }

    abstract val context: StatementContext?

    abstract val parent: AbstractMutableStatementImpl?

    override fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
        sqlClient.createSubQuery(table)

    override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery =
        sqlClient.createAssociationSubQuery(table)

    override fun hasVirtualPredicate(): Boolean {
        for (predicate in unfrozenPredicates()) {
            if ((predicate as Ast).hasVirtualPredicate()) {
                return true
            }
        }
        return false
    }

    override fun resolveVirtualPredicate(ctx: AstContext) {
        ctx.pushStatement(this)

        // Resolve real table implementation to get table alias immediately before resolving virtual predicates,
        // this is important because it makes table aliases of SQL looks beautiful
        val tableLikeImplementor = tableLikeImplementor

        if (tableLikeImplementor is BaseTableImplementor) {
            val typedBaseQueryImplementor = tableLikeImplementor.query
            typedBaseQueryImplementor.resolveVirtualPredicate(ctx)
        }

        _predicates = ctx.resolveVirtualPredicates(_predicates)
        val havingPredicates = havingPredicates
        if (havingPredicates.isNotEmpty()) {
            this.havingPredicates = ctx.resolveVirtualPredicates(havingPredicates)
        }
        filterPredicates.replaceAll { ctx.resolveVirtualPredicates(it) }
        ctx.popStatement()
    }

    fun freeze(ctx: AstContext): Boolean {
        if (_frozen) {
            return false
        }
        onFrozen(ctx)
        _frozen = true
        return true
    }

    open fun isFrozen(): Boolean = _frozen

    internal val isFrozen: Boolean
        get() = _frozen

    protected open fun onFrozen(ctx: AstContext) {
        val tableLikeImplementor = tableLikeImplementor
        if (tableLikeImplementor is TableImplementor<*>) {
            val table = tableLikeImplementor
            if (shouldApplyImplicitDiscriminatorPredicate(table)) {
                val discriminatorPredicate = table.discriminatorPredicate
                if (discriminatorPredicate != null) {
                    (_predicates as MutableList<Predicate>).add(discriminatorPredicate)
                }
            }
        }
        filterPredicates.removeAll { t, ps ->
            if (ps.isEmpty()) {
                true
            } else if (t.parent == null || t.joinType == JoinType.INNER) {
                (_predicates as MutableList<Predicate>).addAll(ps)
                true
            } else {
                false
            }
        }
        _predicates = mergePredicates(_predicates)
        filterPredicates.replaceAll { mergePredicates(it) }
    }

    protected open fun shouldApplyImplicitDiscriminatorPredicate(table: TableImplementor<*>): Boolean = true

    open fun applyVirtualPredicates(ctx: AstContext) {
        var modCount = -1
        while (modCount != ctx.modCount()) {
            modCount = ctx.modCount()
            resolveVirtualPredicate(ctx)
        }
    }

    fun applyGlobalFilters(
        astContext: AstContext,
        level: FilterLevel,
        selections: List<@JvmSuppressWildcards Selection<*>>?
    ) {
        applyGlobalFilters(astContext, level, selections, null)
    }

    fun applyGlobalFilters(
        astContext: AstContext,
        level: FilterLevel,
        selections: List<@JvmSuppressWildcards Selection<*>>?,
        queryAnalysis: QueryAnalysis?
    ) {
        if (hasGlobalFilters(level)) {
            applyGlobalFiltersImpl(
                ApplyFilterVisitor(astContext, level, queryAnalysis),
                selections,
                null
            )
        }
    }

    fun applyDataLoaderGlobalFilters(table: TableImplementor<*>) {
        if (!hasGlobalFilters(FilterLevel.DEFAULT)) {
            return
        }
        val astContext = AstContext(sqlClient)
        val visitor = ApplyFilterVisitor(astContext, FilterLevel.DEFAULT)
        for (predicate in unfrozenPredicates()) {
            visitor.apply(this, predicate)
        }
        for (order in orders) {
            visitor.apply(this, order)
        }
        @Suppress("UNUSED_EXPRESSION")
        tableLikeImplementor
        applyGlobalFiltersImpl(visitor, null, table)
    }

    private fun hasGlobalFilters(level: FilterLevel): Boolean {
        if (level == FilterLevel.IGNORE_ALL) {
            return false
        }
        if (level != FilterLevel.IGNORE_USER_FILTERS &&
            (sqlClient.filters as FilterManager).hasUserFilters()
        ) {
            return true
        }
        return sqlClient.entityManager.hasLogicalDeletedTypes(sqlClient.microServiceName)
    }

    internal fun applyGlobalFiltersImpl(
        visitor: ApplyFilterVisitor,
        selections: List<Selection<*>>?,
        start: TableImplementor<*>?
    ) {
        val tableLikeImplementor = tableLikeImplementor
        if (tableLikeImplementor !is TableImplementor<*> &&
            tableLikeImplementor !is BaseTableImplementor
        ) {
            return
        }
        val astContext = visitor.astContext
        astContext.pushStatement(this)
        try {
            if (start != null) {
                applyGlobalFilterImpl(visitor, start)
            } else if (tableLikeImplementor is TableImplementor<*>) {
                applyGlobalFilterImpl(visitor, tableLikeImplementor)
            } else {
                (tableLikeImplementor as BaseTableImplementor)
                    .query
                    .applyGlobalFilters(
                        astContext,
                        visitor.level,
                        visitor.getQueryAnalysis()
                            ?: throw NullPointerException()
                    )
            }
            APPLY_STEP@ while (true) {
                val currentModCount = modCount()
                if (selections != null) {
                    for (selection in selections) {
                        if (!visitor.isApplied(this, selection)) {
                            Ast.from(selection, astContext).accept(visitor)
                            if (currentModCount != modCount()) {
                                continue@APPLY_STEP
                            }
                            visitor.apply(this, selection)
                        }
                    }
                }
                for (predicate in predicates) {
                    if (!visitor.isApplied(this, predicate)) {
                        (predicate as Ast).accept(visitor)
                        if (currentModCount != modCount()) {
                            continue@APPLY_STEP
                        }
                        visitor.apply(this, predicate)
                    }
                }
                for (groupExpr in groupExpressions) {
                    if (!visitor.isApplied(this, groupExpr)) {
                        (groupExpr as Ast).accept(visitor)
                        if (currentModCount != modCount()) {
                            continue@APPLY_STEP
                        }
                        visitor.apply(this, groupExpr)
                    }
                }
                for (havingPredicate in havingPredicates) {
                    if (!visitor.isApplied(this, havingPredicate)) {
                        (havingPredicate as Ast).accept(visitor)
                        if (currentModCount != modCount()) {
                            continue@APPLY_STEP
                        }
                        visitor.apply(this, havingPredicate)
                    }
                }
                for (order in orders) {
                    if (!visitor.isApplied(this, order)) {
                        (order.expression as Ast).accept(visitor)
                        if (currentModCount != modCount()) {
                            continue@APPLY_STEP
                        }
                        visitor.apply(this, order)
                    }
                }
                break
            }
        } finally {
            astContext.popStatement()
        }
    }

    internal fun applyGlobalFilterImpl(visitor: ApplyFilterVisitor, table: TableImplementor<*>) {
        val level = visitor.level
        if (level == FilterLevel.IGNORE_ALL || filterPredicates.get(table) != null) {
            return
        }
        val globalFilter: Filter<Props>? =
            if (level == FilterLevel.IGNORE_USER_FILTERS || isRootUserFilterIgnored(table)) {
                sqlClient.filters.getLogicalDeletedFilter(table.immutableType)
            } else {
                sqlClient.filters.getFilter(table.immutableType)
            }
        if (globalFilter != null) {
            val args = FilterArgsImpl<Props>(
                table,
                TableProxies.wrap<Table<*>>(table),
                false
            )
            globalFilter.filter(args)
            whereByFilter(table, args.toPredicates())
            modify()
        }
    }

    private fun isRootUserFilterIgnored(table: TableImplementor<*>): Boolean {
        val ctx = context
        return ctx != null &&
            ctx.isRootUserFiltersIgnored &&
            table === tableLikeImplementor
    }

    open fun validateMutable() {
        if (_frozen) {
            throw IllegalStateException(
                "Cannot mutate the statement because it has been frozen"
            )
        }
    }

    open val purpose: ExecutionPurpose
        get() = context!!.purpose

    override fun where(vararg predicates: Predicate?): Filterable {
        validateMutable()
        for (predicate in predicates) {
            if (predicate != null) {
                (_predicates as MutableList<Predicate>).add(predicate)
                modify()
            }
        }
        return this
    }

    fun modCount(): Int = _modCount

    protected fun modify() {
        _modCount++
        parent?.modify()
    }

    internal class ApplyFilterVisitor : AstVisitor {

        val level: FilterLevel

        private val appliedSet: IdentityPairSet<AbstractMutableStatementImpl, Any> =
            IdentityPairSet()

        constructor(ctx: AstContext, level: FilterLevel) : this(ctx, level, null)

        constructor(
            ctx: AstContext,
            level: FilterLevel,
            queryAnalysis: QueryAnalysis?
        ) : super(ctx, queryAnalysis) {
            this.level = level
        }

        override fun visitSubQuery(subQuery: TypedSubQuery<*>): Boolean {
            if (subQuery is ConfigurableSubQueryImpl<*>) {
                val query = subQuery
                val statement = query.mutableQuery
                FilterManager.executing(query.mutableQuery.filterOwner()) {
                    // Selections can introduce joins and nested subqueries that are absent from predicates.
                    statement.applyGlobalFiltersImpl(this, query.getSelections(), null)
                }
                return false
            }
            return true
        }

        override fun visitTableReference(table: RealTable, prop: ImmutableProp?, rawId: Boolean) {
            val ctx = astContext
            var currentTable: RealTable? = table
            var implementor = table.tableLikeImplementor
            if (implementor is TableImplementor<*>) {
                val tableImplementor = implementor
                val rawIdProp = prop != null && prop.isId &&
                    (rawId || TableUtils.isRawIdAllowed(tableImplementor, ctx.sqlClient))
                if (rawIdProp) {
                    currentTable = table.parent
                }
            }
            while (currentTable != null) {
                val current = currentTable
                implementor = current.tableLikeImplementor
                if (implementor is TableImplementor<*>) {
                    val tableImplementor = implementor
                    // The base query already filters its selected entity. Descendant
                    // joins belong to the outer query, but traversal must stop here.
                    if (isBaseTableSelectionRoot(tableImplementor)) {
                        break
                    }
                    filterOwner(tableImplementor).applyGlobalFilterImpl(this, tableImplementor)
                } else if (implementor is BaseTableImplementor) {
                    implementor.query.applyGlobalFilters(
                        ctx,
                        level,
                        getQueryAnalysis()
                            ?: throw NullPointerException()
                    )
                }
                currentTable = current.parent
            }
        }

        private fun isBaseTableSelectionRoot(table: TableImplementor<*>): Boolean {
            val owner = table.baseTableOwner ?: return false
            val selection: Selection<*> = owner.baseTable.selections[owner.index]
            return selection is Table<*> &&
                TableProxies.resolve(selection, astContext) === table
        }

        private fun filterOwner(table: TableImplementor<*>): AbstractMutableStatementImpl =
            if (table.baseTableOwner != null) {
                astContext.statement
            } else {
                table.statement
            }

        fun getQueryAnalysis(): QueryAnalysis? {
            val queryRenderContext = queryRenderContext
            return queryRenderContext?.getAnalysis()
        }

        override fun visitTableFetcher(table: RealTable, fetcher: Fetcher<*>) {
            val implementor = table.tableLikeImplementor
            if (implementor is TableImplementor<*>) {
                ApplyJoinFetcherFilterVisitor(
                    astContext.sqlClient,
                    implementor
                ).visit(fetcher)
            }
        }

        fun isApplied(statement: AbstractMutableStatementImpl, selection: Selection<*>): Boolean =
            appliedSet.has(statement, selection)

        fun isApplied(statement: AbstractMutableStatementImpl, expression: Expression<*>): Boolean =
            appliedSet.has(statement, expression)

        fun isApplied(statement: AbstractMutableStatementImpl, order: Order): Boolean =
            appliedSet.has(statement, order)

        fun apply(statement: AbstractMutableStatementImpl, selection: Selection<*>): Boolean =
            appliedSet.add(statement, selection)

        fun apply(statement: AbstractMutableStatementImpl, expression: Expression<*>) {
            appliedSet.add(statement, expression)
        }

        fun apply(statement: AbstractMutableStatementImpl, order: Order) {
            appliedSet.add(statement, order)
        }

        private inner class ApplyJoinFetcherFilterVisitor(
            sqlClient: JSqlClientImplementor,
            private var tableImplementor: TableImplementor<*>
        ) : JoinFetchFieldVisitor(sqlClient) {

            override fun enter(field: Field): TableImplementor<*> {
                val oldTableImplementor = tableImplementor
                val newTableImplementor =
                    oldTableImplementor.joinFetchImplementor(
                        field.prop,
                        oldTableImplementor.baseTableOwner
                    )
                filterOwner(newTableImplementor)
                    .applyGlobalFilterImpl(this@ApplyFilterVisitor, newTableImplementor)
                tableImplementor = newTableImplementor
                return oldTableImplementor
            }

            override fun leave(field: Field, enterValue: Any?) {
                tableImplementor = enterValue as TableImplementor<*>
            }
        }
    }

    companion object {

        @JvmStatic
        protected fun mergePredicates(predicates: List<Predicate>): List<Predicate> {
            if (predicates.size < 2) {
                return predicates
            }
            @Suppress("UNCHECKED_CAST")
            VirtualPredicateMergedResult.removeEmptyResult(predicates as MutableList<*>)
            return Collections.singletonList(
                Predicate.and(
                    *predicates.toTypedArray()
                )!!
            )
        }
    }
}
