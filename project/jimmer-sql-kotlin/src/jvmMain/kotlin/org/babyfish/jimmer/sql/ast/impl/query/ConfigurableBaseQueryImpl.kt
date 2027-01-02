package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.base.AbstractBaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableKind
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbols
import org.babyfish.jimmer.sql.ast.impl.base.EntityBaseTableFactory
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query1
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query2
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query3
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query4
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query5
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query6
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query7
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query8
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery.Query9
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.base.BaseTable1
import org.babyfish.jimmer.sql.ast.table.base.BaseTable2
import org.babyfish.jimmer.sql.ast.table.base.BaseTable3
import org.babyfish.jimmer.sql.ast.table.base.BaseTable4
import org.babyfish.jimmer.sql.ast.table.base.BaseTable5
import org.babyfish.jimmer.sql.ast.table.base.BaseTable6
import org.babyfish.jimmer.sql.ast.table.base.BaseTable7
import org.babyfish.jimmer.sql.ast.table.base.BaseTable8
import org.babyfish.jimmer.sql.ast.table.base.BaseTable9
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TupleCreator
import java.time.temporal.Temporal
import java.util.ArrayList
import java.util.Collections
import java.util.Date

open class ConfigurableBaseQueryImpl<T : TableLike<*>> private constructor(
    private val baseTableFactory: BaseTableFactory<*, *>?,
    baseTableSymbol: BaseTableSymbol?,
    baseTable: T?,
    data: TypedQueryData,
    baseQuery: AbstractMutableQueryImpl
) : AbstractConfigurableTypedQueryImpl(data, baseQuery), ConfigurableBaseQuery<T>, TypedBaseQueryImplementor<T> {

    internal constructor(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        mutableQuery: MutableBaseQueryImpl,
        baseTableFactory: BaseTableFactory<*, *>?
    ) : this(
        baseTableFactory,
        null,
        null,
        TypedQueryData(selections, tupleCreator),
        mutableQuery
    )

    internal constructor(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?,
        mutableQuery: MutableBaseQueryImpl
    ) : this(selections, tupleCreator, mutableQuery, null)

    private var baseTableSymbol: BaseTableSymbol? = baseTableSymbol

    private var baseTable: T? = baseTable

    private var mergedBy: MergedBaseQueryImpl<T>? = null

    override val mutableQuery: MutableBaseQueryImpl
        get() = super.mutableQuery as MutableBaseQueryImpl

    fun isFullTableSelectionRequired(): Boolean {
        if (baseTableFactory != EntityBaseTableFactory.INSTANCE) {
            return false
        }
        if (data.distinct) {
            return true
        }
        var merged = mergedBy
        while (merged != null) {
            if (merged.isDuplicateSensitive()) {
                return true
            }
            merged = merged.getMergedBy()
        }
        return false
    }

    override fun limit(limit: Int): ConfigurableBaseQuery<T> = limitImpl(limit, null)

    override fun offset(offset: Long): ConfigurableBaseQuery<T> = limitImpl(null, offset)

    override fun limit(limit: Int, offset: Long): ConfigurableBaseQuery<T> = limitImpl(limit, offset)

    private fun limitImpl(limit: Int?, offset: Long?): ConfigurableBaseQuery<T> {
        val data = data
        val newLimit = limit ?: data.limit
        val newOffset = offset ?: data.offset
        if (data.limit == newLimit && data.offset == newOffset) {
            return this
        }
        if (newLimit < 0) {
            throw IllegalArgumentException("'limit' can not be less than 0")
        }
        if (newOffset < 0) {
            throw IllegalArgumentException("'offset' can not be less than 0")
        }
        return ConfigurableBaseQueryImpl(
            baseTableFactory,
            baseTableSymbol,
            baseTable,
            data.limit(newLimit, newOffset),
            mutableQuery
        )
    }

    override fun distinct(): ConfigurableBaseQuery<T> {
        val data = data
        if (data.distinct) {
            return this
        }
        return ConfigurableBaseQueryImpl(
            baseTableFactory,
            baseTableSymbol,
            baseTable,
            data.distinct(),
            mutableQuery
        )
    }

    override fun hint(hint: String?): ConfigurableBaseQuery<T> {
        val data = data
        return ConfigurableBaseQueryImpl(
            baseTableFactory,
            baseTableSymbol,
            baseTable,
            data.hint(hint),
            mutableQuery
        )
    }

    override fun asBaseTable(): T = asBaseTable(null, false)

    override fun asCteBaseTable(): T = asBaseTable(null, true)

    fun getBaseTable(): T {
        return baseTable ?: throw IllegalArgumentException(
            "`asBaseTable`/`asCteBaseTable` has not been invoked"
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun asBaseTable(selectionLayout: BaseTableSelectionLayout?, cte: Boolean): T {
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
        var symbol = baseTableSymbol
        if (symbol != null) {
            AbstractBaseTableSymbol.validateCte(symbol, cte)
            return symbol
        }
        symbol = mergedBy?.asBaseTableSymbol(selectionLayout, cte)
            ?: BaseTableSymbols.of(
                this,
                data.selections,
                selectionLayout,
                if (cte) BaseTableKind.CTE else BaseTableKind.DERIVED,
                baseTableFactory
            )
        baseTableSymbol = symbol
        return symbol
    }

    protected override fun bindParent(visitor: AstVisitor) {
        mutableQuery.bindParent(visitor.astContext.statement)
    }

    override fun accept(visitor: AstVisitor) {
        bindParent(visitor)
        acceptImpl(visitor)
    }

    override fun renderTo(abstractBuilder: AbstractSqlBuilder<*>) {
        val builder = abstractBuilder.assertSimple()
        renderTo(builder, builder.queryRenderContext?.getBaseSelectionRender(this))
    }

    override fun applyGlobalFilters(astContext: AstContext, level: FilterLevel, queryAnalysis: QueryAnalysis) {
        val mutableQuery = mutableQuery
        if (!mutableQuery.isFrozen()) {
            applyVirtualPredicates(astContext)
            mutableQuery.applyGlobalFilters(astContext, level, data.selections, queryAnalysis)
        }
    }

    override fun resolveRootTable(table: Table<*>): TableImplementor<*>? {
        val mutableQuery = mutableQuery
        val tableLikeImplementor = mutableQuery.tableLikeImplementor
        if (tableLikeImplementor is BaseTableImplementor) {
            return tableLikeImplementor.query.resolveRootTable(table)
        }
        val rootTable = mutableQuery.table
        return if (rootTable != null && AbstractTypedTable.__refEquals(rootTable, table)) {
            mutableQuery.tableLikeImplementor as TableImplementor<*>
        } else {
            null
        }
    }

    override fun firstConfigurableQuery(): ConfigurableBaseQueryImpl<*> = this

    override fun collectConfigurableQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>) {
        queries.add(this)
    }

    override fun collectCteDependencyQueries(queries: MutableList<ConfigurableBaseQueryImpl<*>>) {
        val mergedBy = mergedBy
        if (mergedBy != null) {
            mergedBy.collectCteDependencyQueries(queries)
        } else {
            queries.add(this)
        }
    }

    protected override fun rendersCteDeclarations(): Boolean = false

    override fun getMergedBy(): MergedBaseQueryImpl<T>? = mergedBy

    override fun setMergedBy(mergedBaseQuery: MergedBaseQueryImpl<T>?) {
        if (this.baseTableSymbol != null) {
            throw IllegalStateException(
                "The base query cannot be merged after its `asBaseTable()` is called"
            )
        }
        if (this.mergedBy != null && this.mergedBy !== mergedBaseQuery) {
            throw IllegalArgumentException(
                "This current base-query has been merged by another merged base query"
            )
        }
        this.mergedBy = mergedBaseQuery
    }

    internal class Query1Impl<S1 : Selection<*>>(
        selection: Selection<*>,
        mutableQuery: MutableBaseQueryImpl
    ) : ConfigurableBaseQueryImpl<BaseTable1<S1>>(
        Collections.singletonList(selection),
        null,
        mutableQuery
    ), Query1<S1> {

        override fun <T : Table<*>> addSelect(table: T): Query2<S1, T> = Query2Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query2<S1, T> =
            Query2Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query2<S1, Expression<V>> = Query2Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query2<S1, StringExpression> = Query2Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query2<S1, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query2Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query2<S1, ComparableExpression<V>> =
            Query2Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query2<S1, DateExpression<V>> =
            Query2Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query2<S1, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query2Impl(this, expr)
    }

    private class Query2Impl<S1 : Selection<*>, S2 : Selection<*>>(
        prev: Query1Impl<S1>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable2<S1, S2>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query2<S1, S2> {

        override fun <T : Table<*>> addSelect(table: T): Query3<S1, S2, T> = Query3Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query3<S1, S2, T> =
            Query3Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query3<S1, S2, Expression<V>> = Query3Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query3<S1, S2, StringExpression> = Query3Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query3<S1, S2, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query3Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query3<S1, S2, ComparableExpression<V>> =
            Query3Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query3<S1, S2, DateExpression<V>> =
            Query3Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query3<S1, S2, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query3Impl(this, expr)
    }

    private class Query3Impl<S1 : Selection<*>, S2 : Selection<*>, S3 : Selection<*>>(
        prev: Query2Impl<S1, S2>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable3<S1, S2, S3>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query3<S1, S2, S3> {

        override fun <T : Table<*>> addSelect(table: T): Query4<S1, S2, S3, T> = Query4Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query4<S1, S2, S3, T> =
            Query4Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query4<S1, S2, S3, Expression<V>> = Query4Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query4<S1, S2, S3, StringExpression> = Query4Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query4<S1, S2, S3, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query4Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query4<S1, S2, S3, ComparableExpression<V>> =
            Query4Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query4<S1, S2, S3, DateExpression<V>> =
            Query4Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query4<S1, S2, S3, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query4Impl(this, expr)
    }

    private class Query4Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>
    >(
        prev: Query3Impl<S1, S2, S3>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable4<S1, S2, S3, S4>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query4<S1, S2, S3, S4> {

        override fun <T : Table<*>> addSelect(table: T): Query5<S1, S2, S3, S4, T> = Query5Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query5<S1, S2, S3, S4, T> =
            Query5Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query5<S1, S2, S3, S4, Expression<V>> = Query5Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query5<S1, S2, S3, S4, StringExpression> = Query5Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query5<S1, S2, S3, S4, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query5Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query5<S1, S2, S3, S4, ComparableExpression<V>> =
            Query5Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query5<S1, S2, S3, S4, DateExpression<V>> =
            Query5Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query5<S1, S2, S3, S4, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query5Impl(this, expr)
    }

    private class Query5Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>
    >(
        prev: Query4Impl<S1, S2, S3, S4>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable5<S1, S2, S3, S4, S5>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query5<S1, S2, S3, S4, S5> {

        override fun <T : Table<*>> addSelect(table: T): Query6<S1, S2, S3, S4, S5, T> = Query6Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query6<S1, S2, S3, S4, S5, T> =
            Query6Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query6<S1, S2, S3, S4, S5, Expression<V>> = Query6Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query6<S1, S2, S3, S4, S5, StringExpression> = Query6Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query6<S1, S2, S3, S4, S5, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query6Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query6<S1, S2, S3, S4, S5, ComparableExpression<V>> =
            Query6Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query6<S1, S2, S3, S4, S5, DateExpression<V>> =
            Query6Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query6<S1, S2, S3, S4, S5, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query6Impl(this, expr)
    }

    private class Query6Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>
    >(
        prev: Query5Impl<S1, S2, S3, S4, S5>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable6<S1, S2, S3, S4, S5, S6>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query6<S1, S2, S3, S4, S5, S6> {

        override fun <T : Table<*>> addSelect(table: T): Query7<S1, S2, S3, S4, S5, S6, T> = Query7Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query7<S1, S2, S3, S4, S5, S6, T> =
            Query7Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query7<S1, S2, S3, S4, S5, S6, Expression<V>> =
            Query7Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query7<S1, S2, S3, S4, S5, S6, StringExpression> =
            Query7Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query7<S1, S2, S3, S4, S5, S6, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query7Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query7<S1, S2, S3, S4, S5, S6, ComparableExpression<V>> =
            Query7Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query7<S1, S2, S3, S4, S5, S6, DateExpression<V>> =
            Query7Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query7<S1, S2, S3, S4, S5, S6, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query7Impl(this, expr)
    }

    private class Query7Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>
    >(
        prev: Query6Impl<S1, S2, S3, S4, S5, S6>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable7<S1, S2, S3, S4, S5, S6, S7>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query7<S1, S2, S3, S4, S5, S6, S7> {

        override fun <T : Table<*>> addSelect(table: T): Query8<S1, S2, S3, S4, S5, S6, S7, T> = Query8Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query8<S1, S2, S3, S4, S5, S6, S7, T> =
            Query8Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, Expression<V>> =
            Query8Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query8<S1, S2, S3, S4, S5, S6, S7, StringExpression> =
            Query8Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query8Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, ComparableExpression<V>> =
            Query8Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, DateExpression<V>> =
            Query8Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query8Impl(this, expr)
    }

    private class Query8Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>
    >(
        prev: Query7Impl<S1, S2, S3, S4, S5, S6, S7>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable8<S1, S2, S3, S4, S5, S6, S7, S8>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query8<S1, S2, S3, S4, S5, S6, S7, S8> {

        override fun <T : Table<*>> addSelect(table: T): Query9<S1, S2, S3, S4, S5, S6, S7, S8, T> =
            Query9Impl(this, table)

        override fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query9<S1, S2, S3, S4, S5, S6, S7, S8, T> =
            Query9Impl(this, expr)

        override fun <V> addSelect(expr: Expression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, Expression<V>> =
            Query9Impl(this, expr)

        override fun addSelect(expr: StringExpression): Query9<S1, S2, S3, S4, S5, S6, S7, S8, StringExpression> =
            Query9Impl(this, expr)

        override fun <V> addSelect(expr: NumericExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, NumericExpression<V>>
            where V : Number, V : Comparable<V> = Query9Impl(this, expr)

        override fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, ComparableExpression<V>> =
            Query9Impl(this, expr)

        override fun <V : Date> addSelect(expr: DateExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, DateExpression<V>> =
            Query9Impl(this, expr)

        override fun <V> addSelect(expr: TemporalExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*> = Query9Impl(this, expr)
    }

    private class Query9Impl<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>,
        S9 : Selection<*>
    >(
        prev: Query8Impl<S1, S2, S3, S4, S5, S6, S7, S8>,
        selection: Selection<*>
    ) : ConfigurableBaseQueryImpl<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>>(
        selections(prev, selection),
        null,
        prev.mutableQuery
    ), Query9<S1, S2, S3, S4, S5, S6, S7, S8, S9>

    companion object {

        private fun selections(prev: ConfigurableBaseQueryImpl<*>, selection: Selection<*>): List<Selection<*>> {
            val oldSelections = prev.getSelections()
            val selections = ArrayList<Selection<*>>(oldSelections.size + 1)
            selections.addAll(oldSelections)
            selections.add(selection)
            return selections
        }
    }
}
