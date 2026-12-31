package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.ExistsPredicate
import org.babyfish.jimmer.sql.ast.impl.mutation.MutationQuerySupport
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.impl.FilterManager
import org.babyfish.jimmer.sql.fetcher.impl.FetcherSelection
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.time.temporal.Temporal
import java.util.Date
import java.util.function.Supplier

open class MutableSubQueryImpl : AbstractMutableQueryImpl, MutableSubQuery {

    private var _parent: AbstractMutableStatementImpl? = null

    private var ctx: StatementContext? = null

    private val _filterOwner: Filter<*>? = FilterManager.currentFilter()

    constructor(
        parent: AbstractMutableStatementImpl,
        immutableType: ImmutableType
    ) : super(parent.sqlClient, immutableType) {
        val ctx = parent.context
            ?: throw IllegalStateException(
                "The parent cannot be fluent statement whose context is not resolved"
            )
        this._parent = parent
        this.ctx = ctx
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType
    ) : super(sqlClient, immutableType)

    constructor(
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>
    ) : super(sqlClient, table)

    constructor(
        parent: AbstractMutableStatementImpl,
        table: TableProxy<*>
    ) : super(parent.sqlClient, table) {
        val ctx = parent.context
        this._parent = parent
        this.ctx = ctx
    }

    override val parent: AbstractMutableStatementImpl?
        get() = _parent

    override val context: StatementContext?
        get() = ctx

    @Suppress("UNCHECKED_CAST")
    override fun where(vararg predicates: Predicate?): MutableSubQueryImpl {
        return super.where(*predicates) as MutableSubQueryImpl
    }

    /**
     * This method is deprecated, using `Dynamic Predicates`
     * is a more convenient approach.
     *
     * Please look at this example:
     * ```
     * whereIf(name != null, table.name().eq(name))
     * ```
     * When `name` is null, this code works because
     * `eq(null)` is automatically translated by Jimmer
     * to `isNull()`, which doesn't cause an exception.
     *
     * Let's look at another example:
     * ```
     * whereIf(minPrice != null, table.price().ge(minPrice))
     * ```
     * Except RUST marco, almost all programming languages
     * calculate all parameters first and then call the function.
     * Therefore, before `whereIf` is executed, `ge(null)`
     * already causes an exception.
     *
     * For this reason, `whereIf` provides an overloaded form with a lambda parameter:
     * ```
     * whereIf(minPrice != null, () -> table.price().ge(minPrice))
     * ```
     * Although this overloaded form can solve this problem,
     * it ultimately adds a mental burden during development.
     *
     * Therefore, Jimmer provides `Dynamic Predicates`
     *
     * - **Java**: eqIf, neIf, ltIf, leIf, gtIf, geIf, likeIf, ilikeIf, betweenIf
     * - **Kotlin**: eq?, ne?, lt?, le?, gt?, ge?, like?, ilike?, betweenIf?
     *
     * Taking Java's `geIf` as an example, this functionality
     * is ultimately implemented like this.
     * ```
     * where(table.price().geIf(minPrice))
     * ```
     */
    @OldChain
    @Deprecated("This method is deprecated, using Dynamic Predicates is a more convenient approach.")
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableSubQueryImpl {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableSubQueryImpl {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @Suppress("UNCHECKED_CAST")
    override fun groupBy(vararg expressions: Expression<*>): MutableSubQueryImpl {
        return super.groupBy(*expressions) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun having(vararg predicates: Predicate?): MutableSubQueryImpl {
        return super.having(*predicates) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg expressions: Expression<*>): MutableSubQueryImpl {
        return super.orderBy(*expressions) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableSubQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *expressions) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg orders: Order): MutableSubQueryImpl {
        return super.orderBy(*orders) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableSubQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *orders) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableSubQueryImpl {
        return super.orderBy(orders) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(
        condition: Boolean,
        orders: List<@JvmSuppressWildcards Order>
    ): MutableSubQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, orders) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableSubQueryImpl {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, block) as MutableSubQueryImpl
    }

    @Suppress("UNCHECKED_CAST")
    override fun <R> select(selection: Selection<R>): ConfigurableSubQuery<R> {
        if (selection is FetcherSelection<*>) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl.of<R>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery<R>
    }

    @Suppress("UNCHECKED_CAST")
    override fun select(selection: StringExpression): ConfigurableSubQuery.Str {
        return ConfigurableSubQueryImpl.of<String>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery.Str
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Comparable<*>> select(
        selection: ComparableExpression<T>
    ): ConfigurableSubQuery.Cmp<T> {
        return ConfigurableSubQueryImpl.of<T>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery.Cmp<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <N> select(
        selection: NumericExpression<N>
    ): ConfigurableSubQuery.Num<N>
        where N : Number, N : Comparable<N> {
        return ConfigurableSubQueryImpl.of<N>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery.Num<N>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Date> select(
        selection: DateExpression<T>
    ): ConfigurableSubQuery.Dt<T> {
        return ConfigurableSubQueryImpl.of<T>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery.Dt<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T> select(
        selection: TemporalExpression<T>
    ): ConfigurableSubQuery.Tp<T>
        where T : Temporal, T : Comparable<*> {
        return ConfigurableSubQueryImpl.of<T>(
            TypedQueryData(listOf<Selection<*>>(selection), null),
            this
        ) as ConfigurableSubQuery.Tp<T>
    }

    override fun <T1, T2> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>
    ): ConfigurableSubQuery<Tuple2<T1, T2>> {
        if (selection1 is FetcherSelection<*> || selection2 is FetcherSelection<*>) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple2<T1, T2>>(
            TypedQueryData(listOf<Selection<*>>(selection1, selection2), null),
            this
        )
    }

    override fun <T1, T2, T3> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>
    ): ConfigurableSubQuery<Tuple3<T1, T2, T3>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple3<T1, T2, T3>>(
            TypedQueryData(
                listOf<Selection<*>>(selection1, selection2, selection3),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>
    ): ConfigurableSubQuery<Tuple4<T1, T2, T3, T4>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple4<T1, T2, T3, T4>>(
            TypedQueryData(
                listOf<Selection<*>>(selection1, selection2, selection3, selection4),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4, T5> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>
    ): ConfigurableSubQuery<Tuple5<T1, T2, T3, T4, T5>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
            || selection5 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple5<T1, T2, T3, T4, T5>>(
            TypedQueryData(
                listOf<Selection<*>>(
                    selection1,
                    selection2,
                    selection3,
                    selection4,
                    selection5
                ),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4, T5, T6> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>
    ): ConfigurableSubQuery<Tuple6<T1, T2, T3, T4, T5, T6>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
            || selection5 is FetcherSelection<*>
            || selection6 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple6<T1, T2, T3, T4, T5, T6>>(
            TypedQueryData(
                listOf<Selection<*>>(
                    selection1,
                    selection2,
                    selection3,
                    selection4,
                    selection5,
                    selection6
                ),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4, T5, T6, T7> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>
    ): ConfigurableSubQuery<Tuple7<T1, T2, T3, T4, T5, T6, T7>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
            || selection5 is FetcherSelection<*>
            || selection6 is FetcherSelection<*>
            || selection7 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple7<T1, T2, T3, T4, T5, T6, T7>>(
            TypedQueryData(
                listOf<Selection<*>>(
                    selection1,
                    selection2,
                    selection3,
                    selection4,
                    selection5,
                    selection6,
                    selection7
                ),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>
    ): ConfigurableSubQuery<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
            || selection5 is FetcherSelection<*>
            || selection6 is FetcherSelection<*>
            || selection7 is FetcherSelection<*>
            || selection8 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(
            TypedQueryData(
                listOf<Selection<*>>(
                    selection1,
                    selection2,
                    selection3,
                    selection4,
                    selection5,
                    selection6,
                    selection7,
                    selection8
                ),
                null
            ),
            this
        )
    }

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>,
        selection9: Selection<T9>
    ): ConfigurableSubQuery<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> {
        if (selection1 is FetcherSelection<*>
            || selection2 is FetcherSelection<*>
            || selection3 is FetcherSelection<*>
            || selection4 is FetcherSelection<*>
            || selection5 is FetcherSelection<*>
            || selection6 is FetcherSelection<*>
            || selection7 is FetcherSelection<*>
            || selection8 is FetcherSelection<*>
            || selection9 is FetcherSelection<*>
        ) {
            throw IllegalArgumentException("Fetcher selection cannot be accepted by sub query")
        }
        return ConfigurableSubQueryImpl<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(
            TypedQueryData(
                listOf<Selection<*>>(
                    selection1,
                    selection2,
                    selection3,
                    selection4,
                    selection5,
                    selection6,
                    selection7,
                    selection8,
                    selection9
                ),
                null
            ),
            this
        )
    }

    override fun exists(): Predicate {
        return ExistsPredicate.of(this, false)
    }

    override fun notExists(): Predicate {
        return ExistsPredicate.of(this, true)
    }

    override fun bindParent(parent: AbstractMutableStatementImpl) {
        val existing = _parent
        if (existing == null) {
            _parent = parent
            ctx = parent.context
        } else if (!MutationQuerySupport.isCompatibleParent(existing, parent)) {
            throw IllegalStateException(
                "The sub query cannot be added to parent query \"" +
                    parent +
                    "\" because it is belong to another parent query \"" +
                    existing +
                    "\""
            )
        }
    }

    override fun resolveVirtualPredicate(ctx: AstContext) {
        bindParent(ctx.statement!!)
        super.resolveVirtualPredicate(ctx)
    }

    fun filterOwner(): Filter<*>? {
        return _filterOwner
    }
}
