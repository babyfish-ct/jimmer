package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.base.AbstractBaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableKind
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbols
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableTypeProvider
import org.babyfish.jimmer.sql.ast.query.TypedBaseQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.Collections
import java.util.IdentityHashMap

@Suppress("UNCHECKED_CAST")
open class MergedBaseQueryImpl<T : TableLike<*>> private constructor(
    @JvmField val sqlClient: JSqlClientImplementor,
    private val operator: String,
    queries: Array<out TypedBaseQuery<T>>,
    recursiveBaseQueryCreators: Array<out RecursiveBaseQueryCreator<T>>?
) : TypedBaseQuery<T>, TypedBaseQueryImplementor<T> {

    private var queryArray: Array<TypedBaseQueryImplementor<T>>

    private var expandedQueryArray: Array<ConfigurableBaseQueryImpl<T>>

    private val baseTableFactory: BaseTableFactory<*, *>?

    private var baseTableSymbol: BaseTableSymbol? = null

    private var baseTable: T? = null

    private var derivedItemBaseTables: MutableMap<ConfigurableBaseQueryImpl<*>, BaseTableSymbol>? = null

    private var cteItemBaseTables: MutableMap<ConfigurableBaseQueryImpl<*>, BaseTableSymbol>? = null

    private var mergedBy: MergedBaseQueryImpl<T>? = null

    private val recursive: Boolean = recursiveBaseQueryCreators != null

    private var recursiveCreators: Array<out RecursiveBaseQueryCreator<T>>? = null

    init {
        for (query in queries) {
            (query as TypedBaseQueryImplementor<T>).setMergedBy(this)
        }

        if (recursiveBaseQueryCreators != null) {
            if (recursiveBaseQueryCreators.size < 1) {
                throw IllegalArgumentException("`recursiveBaseQueryCreators.length` must not be less than 2")
            }
            if (queries.size < 1) {
                throw IllegalArgumentException("no start query for recursive CTE")
            }
        } else if (queries.size < 2) {
            throw IllegalArgumentException("`queries.length` must not be less than 2")
        }
        val queryArr = Array<TypedBaseQueryImplementor<T>>(queries.size) {
            queries[it] as TypedBaseQueryImplementor<T>
        }
        val factory = queryArr[0].getBaseTableFactory()
        for (i in 1 until queryArr.size) {
            if (queryArr[i].getBaseTableFactory() !== factory) {
                throw IllegalArgumentException(
                    "Cannot merge base queries with different base table factories"
                )
            }
            validateSelections(
                queryArr[0].getSelections(),
                queryArr[i].getSelections()
            )
        }
        this.queryArray = queryArr
        this.baseTableFactory = factory

        val realQueries = ArrayList<ConfigurableBaseQueryImpl<*>>()
        collectConfigurableQueries(realQueries)
        this.expandedQueryArray = realQueries.toTypedArray() as Array<ConfigurableBaseQueryImpl<T>>

        this.recursiveCreators = recursiveBaseQueryCreators
    }

    fun isDuplicateSensitive(): Boolean = operator != "union all"

    fun isRecursive(): Boolean = recursive

    private fun upgrade() {
        val creators = recursiveCreators ?: return
        val baseTable = asBaseTable(null, true)
        var size = queryArray.size
        val newQueryArr = arrayOfNulls<TypedBaseQueryImplementor<T>>(size + creators.size)
        System.arraycopy(queryArray, 0, newQueryArr, 0, size)
        for (creator in creators) {
            val query = creator.create(
                BaseTableSymbols.recursive(baseTable)
            ) as TypedBaseQueryImplementor<T>
            validateSelections(
                queryArray[0].getSelections(),
                query.getSelections()
            )
            newQueryArr[size++] = query
        }
        this.recursiveCreators = null
        this.queryArray = newQueryArr as Array<TypedBaseQueryImplementor<T>>
        val realQueries = ArrayList<ConfigurableBaseQueryImpl<*>>()
        collectConfigurableQueries(realQueries)
        this.expandedQueryArray = realQueries.toTypedArray() as Array<ConfigurableBaseQueryImpl<T>>
    }

    override fun accept(visitor: AstVisitor) {
        visitor.astContext.visitRecursiveQuery(this) {
            for (query in expandedQueries) {
                query.accept(visitor)
            }
        }
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        builder.enter('?' + operator + '?')
        for (query in queries) {
            builder.separator()
            val wrap = query.requiresSubQueryInMergedOperand(builder)
            if (wrap) {
                builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            }
            query.renderTo(builder)
            if (wrap) {
                builder.leave()
            }
        }
        builder.leave()
    }

    override fun requiresSubQueryInMergedOperand(builder: AbstractSqlBuilder<*>): Boolean {
        for (query in queries) {
            if (query.requiresSubQueryInMergedOperand(builder)) {
                return true
            }
        }
        return false
    }

    override fun hasVirtualPredicate(): Boolean {
        for (query in queries) {
            if (query.hasVirtualPredicate()) {
                return true
            }
        }
        return false
    }

    override fun resolveVirtualPredicate(ctx: AstContext): Ast {
        val queries = this.queries
        for (i in queries.indices) {
            queries[i] = ctx.resolveVirtualPredicate(queries[i]) as TypedBaseQueryImplementor<T>
        }
        return this
    }

    override fun getSelections(): List<Selection<*>> {
        val baseTableSymbol = this.baseTableSymbol
        return baseTableSymbol?.selections ?: queryArray[0].getSelections()
    }

    override fun getSqlClient(): JSqlClientImplementor = sqlClient

    val queries: Array<TypedBaseQueryImplementor<T>>
        get() {
            upgrade()
            return queryArray
        }

    val expandedQueries: Array<ConfigurableBaseQueryImpl<T>>
        get() {
            upgrade()
            return expandedQueryArray
        }

    fun firstQuery(): ConfigurableBaseQueryImpl<T> = expandedQueryArray[0]

    override fun firstConfigurableQuery(): ConfigurableBaseQueryImpl<*> = firstQuery()

    override fun collectConfigurableQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>) {
        upgrade()
        for (query in queryArray) {
            query.collectConfigurableQueries(queries)
        }
    }

    override fun collectCteDependencyQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>) {
        upgrade()
        queries.addAll(expandedQueryArray)
    }

    override fun applyGlobalFilters(astContext: AstContext, level: FilterLevel, queryAnalysis: QueryAnalysis) {
        astContext.visitRecursiveQuery(this) {
            for (query in expandedQueries) {
                query.applyGlobalFilters(astContext, level, queryAnalysis)
            }
        }
    }

    fun itemBaseTable(itemQuery: ConfigurableBaseQueryImpl<*>, cte: Boolean): BaseTableSymbol {
        upgrade()
        val itemBaseTables: MutableMap<ConfigurableBaseQueryImpl<*>, BaseTableSymbol>
        if (cte) {
            itemBaseTables = cteItemBaseTables ?: IdentityHashMap<ConfigurableBaseQueryImpl<*>, BaseTableSymbol>().also {
                cteItemBaseTables = it
            }
        } else {
            itemBaseTables = derivedItemBaseTables ?: IdentityHashMap<ConfigurableBaseQueryImpl<*>, BaseTableSymbol>().also {
                derivedItemBaseTables = it
            }
        }
        return itemBaseTables.computeIfAbsent(itemQuery) {
            BaseTableSymbols.of(
                it,
                it.getSelections(),
                null,
                if (recursive) BaseTableKind.RECURSIVE_CTE else if (cte) BaseTableKind.CTE else BaseTableKind.DERIVED
            )
        }
    }

    override fun resolveRootTable(table: Table<*>): TableImplementor<*>? {
        for (query in queries) {
            val tableImplementor = query.resolveRootTable(table)
            if (tableImplementor != null) {
                return tableImplementor
            }
        }
        return null
    }

    override fun getMergedBy(): MergedBaseQueryImpl<T>? = mergedBy

    override fun setMergedBy(mergedBaseQuery: MergedBaseQueryImpl<T>?) {
        if (this.baseTableSymbol != null) {
            throw IllegalStateException(
                "The base query cannot be merged after its `asBaseTable` is called"
            )
        }
        if (this.mergedBy != null && this.mergedBy !== mergedBaseQuery) {
            throw IllegalArgumentException(
                "This current base-query has been merged by another merged base query"
            )
        }
        this.mergedBy = mergedBaseQuery
    }

    override fun asBaseTable(): T = asBaseTable(null, false)

    override fun asCteBaseTable(): T = asBaseTable(null, true)

    @Suppress("UNCHECKED_CAST")
    override fun asBaseTable(selectionLayout: BaseTableSelectionLayout?, cte: Boolean): T {
        if (!cte && recursive) {
            throw IllegalArgumentException(
                "Recursive base query only be treated as cteBaseTable, not general baseTable"
            )
        }
        val baseTable = this.baseTable
        if (baseTable != null) {
            return AbstractBaseTableSymbol.validateCte(baseTable, cte)
        }
        val symbol = asBaseTableSymbol(selectionLayout, cte)
        val wrapped: TableLike<*> = baseTableFactory?.createNonNull(symbol) ?: symbol
        this.baseTable = wrapped as T
        return wrapped as T
    }

    override fun getBaseTableFactory(): BaseTableFactory<*, *>? = baseTableFactory

    override fun asBaseTableSymbol(selectionLayout: BaseTableSelectionLayout?, cte: Boolean): BaseTableSymbol {
        if (!cte && recursive) {
            throw IllegalArgumentException(
                "Recursive base query only be treated as cteBaseTable, not general baseTable"
            )
        }
        var symbol = baseTableSymbol
        if (symbol != null) {
            AbstractBaseTableSymbol.validateCte(symbol, cte)
            return symbol
        }
        symbol = mergedBy?.asBaseTableSymbol(selectionLayout, cte)
            ?: BaseTableSymbols.of(
                this,
                expandedQueryArray[0].getSelections(),
                selectionLayout,
                if (recursive) BaseTableKind.RECURSIVE_CTE else if (cte) BaseTableKind.CTE else BaseTableKind.DERIVED,
                baseTableFactory
            )
        baseTableSymbol = symbol
        return symbol
    }

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> of(operator: String, vararg queries: TypedBaseQuery<T>): TypedBaseQuery<T> {
            return when (queries.size) {
                0 -> throw IllegalArgumentException("No queries are specified")
                1 -> queries[0]
                else -> MergedBaseQueryImpl(
                    (queries[0] as TypedBaseQueryImplementor<*>).getSqlClient(),
                    operator,
                    queries,
                    null
                )
            }
        }

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> of(
            query: TypedBaseQuery<T>,
            vararg recursiveBaseQueryCreators: RecursiveBaseQueryCreator<T>
        ): TypedBaseQuery<T> {
            if (recursiveBaseQueryCreators.isEmpty()) {
                return query
            }
            return MergedBaseQueryImpl(
                (query as TypedBaseQueryImplementor<*>).getSqlClient(),
                "union all",
                arrayOf<TypedBaseQuery<T>>(query),
                recursiveBaseQueryCreators
            )
        }

        private fun validateSelections(
            list1: List<Selection<*>>,
            list2: List<Selection<*>>
        ) {
            if (list1.size != list2.size) {
                throw IllegalArgumentException(
                    "Cannot merged sub queries with different selections"
                )
            }
            val size = list1.size
            for (index in 0 until size) {
                if (!isSameType(list1[index], list2[index])) {
                    throw IllegalArgumentException(
                        "Cannot merged sub queries with different selections"
                    )
                }
            }
        }

        private fun isSameType(a: Selection<*>, b: Selection<*>): Boolean {
            if (a is TableTypeProvider && b is TableTypeProvider) {
                return a.immutableType == b.immutableType
            }
            if (a is FetcherSelection<*> && b is FetcherSelection<*>) {
                return a.fetcher == b.fetcher
            }
            if (a is Expression<*> && b is Expression<*>) {
                return (a as ExpressionImplementor<*>).type == (b as ExpressionImplementor<*>).type
            }
            return false
        }

        @JvmStatic
        fun from(query: TypedBaseQueryImplementor<*>): MergedBaseQueryImpl<*>? = from0(query, null)

        private fun from0(
            query: TypedBaseQueryImplementor<*>,
            prevMergedBy: MergedBaseQueryImpl<*>?
        ): MergedBaseQueryImpl<*>? {
            val mergedBy = query.getMergedBy() ?: return prevMergedBy
            return from0(mergedBy, mergedBy)
        }
    }
}
