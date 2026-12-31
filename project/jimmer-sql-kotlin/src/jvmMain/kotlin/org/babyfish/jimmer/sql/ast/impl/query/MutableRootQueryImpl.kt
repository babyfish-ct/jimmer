package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.Specification
import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.util.JdbcOptionValidator
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.specification.JSpecification
import org.babyfish.jimmer.sql.ast.query.specification.PredicateApplier
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.TupleCreator
import org.babyfish.jimmer.sql.runtime.TupleMapper
import java.sql.Connection
import java.util.function.Supplier

open class MutableRootQueryImpl<T : TableLike<*>> : AbstractMutableQueryImpl, MutableRootQuery<T> {

    private val ctx: StatementContext

    private var typeMatchMode: TypeMatchMode = TypeMatchMode.POLYMORPHIC

    private var jdbcOptions: JdbcOptions = JdbcOptions.EMPTY

    private var typeMatchPredicateApplied: Boolean = false

    private var manualTypeMatchPredicateApplied: Boolean = false

    constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel
    ) : this(sqlClient, immutableType, purpose, filterLevel, false)

    constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel,
        rootUserFiltersIgnored: Boolean
    ) : super(sqlClient, immutableType) {
        ctx = StatementContext(purpose, filterLevel, rootUserFiltersIgnored)
        tableLikeImplementor
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel
    ) : this(sqlClient, table, purpose, filterLevel, false)

    constructor(
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel,
        rootUserFiltersIgnored: Boolean
    ) : super(sqlClient, table) {
        ctx = StatementContext(purpose, filterLevel, rootUserFiltersIgnored)
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        table: BaseTable,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel
    ) : this(sqlClient, table, purpose, filterLevel, false)

    constructor(
        sqlClient: JSqlClientImplementor,
        table: BaseTable,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel,
        rootUserFiltersIgnored: Boolean
    ) : super(sqlClient, table) {
        ctx = StatementContext(purpose, filterLevel, rootUserFiltersIgnored)
    }

    constructor(
        ctx: StatementContext,
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType
    ) : super(sqlClient, immutableType) {
        this.ctx = ctx
    }

    constructor(
        ctx: StatementContext,
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>
    ) : super(sqlClient, table) {
        this.ctx = ctx
    }

    override val parent: AbstractMutableStatementImpl?
        get() = null

    override val context: StatementContext
        get() = ctx

    override fun <R> select(selection: Selection<R>): ConfigurableRootQuery<T, R> {
        return ConfigurableRootQueryImpl<T, R>(
            typedData(listOf<Selection<*>>(selection), null),
            this
        )
    }

    override fun <T1, T2> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>
    ): ConfigurableRootQuery<T, Tuple2<T1, T2>> {
        return ConfigurableRootQueryImpl<T, Tuple2<T1, T2>>(
            typedData(listOf<Selection<*>>(selection1, selection2), null),
            this
        )
    }

    override fun <T1, T2, T3> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>
    ): ConfigurableRootQuery<T, Tuple3<T1, T2, T3>> {
        return ConfigurableRootQueryImpl<T, Tuple3<T1, T2, T3>>(
            typedData(listOf<Selection<*>>(selection1, selection2, selection3), null),
            this
        )
    }

    override fun <T1, T2, T3, T4> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>
    ): ConfigurableRootQuery<T, Tuple4<T1, T2, T3, T4>> {
        return ConfigurableRootQueryImpl<T, Tuple4<T1, T2, T3, T4>>(
            typedData(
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
    ): ConfigurableRootQuery<T, Tuple5<T1, T2, T3, T4, T5>> {
        return ConfigurableRootQueryImpl<T, Tuple5<T1, T2, T3, T4, T5>>(
            typedData(
                listOf<Selection<*>>(selection1, selection2, selection3, selection4, selection5),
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
    ): ConfigurableRootQuery<T, Tuple6<T1, T2, T3, T4, T5, T6>> {
        return ConfigurableRootQueryImpl<T, Tuple6<T1, T2, T3, T4, T5, T6>>(
            typedData(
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
    ): ConfigurableRootQuery<T, Tuple7<T1, T2, T3, T4, T5, T6, T7>> {
        return ConfigurableRootQueryImpl<T, Tuple7<T1, T2, T3, T4, T5, T6, T7>>(
            typedData(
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
    ): ConfigurableRootQuery<T, Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> {
        return ConfigurableRootQueryImpl<T, Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(
            typedData(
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
    ): ConfigurableRootQuery<T, Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> {
        return ConfigurableRootQueryImpl<T, Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(
            typedData(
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

    override fun <R> select(mapper: TupleMapper<R>): ConfigurableRootQuery<T, R> {
        return ConfigurableRootQueryImpl<T, R>(
            typedData(
                mapper.getSelections(),
                mapper
            ),
            this
        )
    }

    private fun typedData(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<*>?
    ): TypedQueryData {
        return TypedQueryData(selections, tupleCreator, jdbcOptions)
    }

    override fun typeMatchMode(mode: TypeMatchMode): MutableRootQuery<T> {
        validateMutable()
        this.typeMatchMode = mode
        return this
    }

    override fun jdbcFetchSize(fetchSize: Int?): MutableRootQuery<T> {
        validateMutable()
        JdbcOptionValidator.validateLocalFetchSize(fetchSize)
        jdbcOptions = jdbcOptions.fetchSize(fetchSize)
        return this
    }

    override fun jdbcQueryTimeout(queryTimeout: Int?): MutableRootQuery<T> {
        validateMutable()
        JdbcOptionValidator.validateLocalQueryTimeout(queryTimeout)
        jdbcOptions = jdbcOptions.queryTimeout(queryTimeout)
        return this
    }

    protected override fun onFrozen(astContext: AstContext) {
        applyTypeMatchPredicate()
        super.onFrozen(astContext)
    }

    protected override fun shouldApplyImplicitDiscriminatorPredicate(table: TableImplementor<*>): Boolean {
        return !manualTypeMatchPredicateApplied
    }

    private fun applyTypeMatchPredicate() {
        if (typeMatchPredicateApplied) {
            return
        }
        typeMatchPredicateApplied = true
        val tableLikeImplementor = tableLikeImplementor
        if (tableLikeImplementor !is TableImplementor<*>) {
            return
        }
        val table = tableLikeImplementor
        val type = table.immutableType
        val inheritanceInfo = type.inheritanceInfo ?: return
        val resolvedMode = resolveTypeMatchMode(type)
        if (resolvedMode != TypeMatchMode.EXACT) {
            return
        }
        if (!type.isInstantiable) {
            throw ExecutionException(
                "Cannot query inheritance entity type \"" +
                    type +
                    "\" exactly because it is abstract. Query an instantiable type or use " +
                    TypeMatchMode.POLYMORPHIC +
                    " type match mode."
            )
        }
        val value = inheritanceInfo.getDiscriminatorValue(type)
        val expr: PropExpression<Any?> =
            table.get<Any?>(inheritanceInfo.getDiscriminatorProp(type), false)
        manualTypeMatchPredicateApplied = true
        where(expr.eq(value))
    }

    private fun resolveTypeMatchMode(type: ImmutableType): TypeMatchMode {
        if (typeMatchMode == TypeMatchMode.AUTO) {
            return if (type.isInstantiable) TypeMatchMode.EXACT else TypeMatchMode.POLYMORPHIC
        }
        return typeMatchMode
    }

    @Suppress("UNCHECKED_CAST")
    override fun where(vararg predicates: Predicate?): MutableRootQueryImpl<T> {
        return super.where(*predicates) as MutableRootQueryImpl<T>
    }

    override fun where(specification: Specification<*>): MutableRootQuery<T> {
        if (specification !is JSpecification<*, *>) {
            throw IllegalArgumentException(
                "The specification must be instance of \"" +
                    JSpecification::class.java.name +
                    "\""
            )
        }
        return where(specification as JSpecification<*, *>)
    }

    override fun where(specification: JSpecification<*, *>): MutableRootQuery<T> {
        PredicateApplier(this).apply(specification)
        return this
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
    override fun whereIf(condition: Boolean, predicate: Predicate?): MutableRootQueryImpl<T> {
        if (condition) {
            where(predicate)
        }
        return this
    }

    @OldChain
    override fun whereIf(condition: Boolean, block: Supplier<Predicate>): MutableRootQueryImpl<T> {
        if (condition) {
            where(block.get())
        }
        return this
    }

    @Suppress("UNCHECKED_CAST")
    override fun groupBy(vararg expressions: Expression<*>): MutableRootQueryImpl<T> {
        return super.groupBy(*expressions) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun having(vararg predicates: Predicate?): MutableRootQueryImpl<T> {
        return super.having(*predicates) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg expressions: Expression<*>): MutableRootQueryImpl<T> {
        return super.orderBy(*expressions) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg expressions: Expression<*>): MutableRootQueryImpl<T> {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *expressions) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(vararg orders: Order): MutableRootQueryImpl<T> {
        return super.orderBy(*orders) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, vararg orders: Order): MutableRootQueryImpl<T> {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, *orders) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderBy(orders: List<@JvmSuppressWildcards Order>): MutableRootQueryImpl<T> {
        return super.orderBy(orders) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(
        condition: Boolean,
        orders: List<@JvmSuppressWildcards Order>
    ): MutableRootQueryImpl<T> {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, orders) as MutableRootQueryImpl<T>
    }

    @Suppress("UNCHECKED_CAST")
    override fun orderByIf(condition: Boolean, block: Supplier<List<Order>>): MutableRootQueryImpl<T> {
        return super<AbstractMutableQueryImpl>.orderByIf(condition, block) as MutableRootQueryImpl<T>
    }

    override fun exists(con: Connection?): Boolean {
        return select(Expression.constant(1))
            .limit(1)
            .execute()
            .isNotEmpty()
    }

    override fun toString(): String {
        if (getTable<TableLike<*>>() is BaseTable) {
            return "MutableRootQuery{baseTable=" +
                getTable<TableLike<*>>() +
                "}"
        }
        return "MutableRootQuery{type=" +
            type +
            "}"
    }
}
