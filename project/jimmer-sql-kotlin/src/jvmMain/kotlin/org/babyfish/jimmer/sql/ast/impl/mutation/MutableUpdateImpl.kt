package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.lang.Lazy
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.SelectionExecutable
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.LiteralExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.Literals
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TableUsageCollector
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.util.JdbcOptionValidator
import org.babyfish.jimmer.sql.ast.mutation.MutableUpdate
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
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
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.dialect.UpdateJoin
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MultipleJoinColumns
import org.babyfish.jimmer.sql.meta.SingleColumn
import org.babyfish.jimmer.sql.runtime.ConnectionManager
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.JdbcOptions
import org.babyfish.jimmer.sql.runtime.Selectors
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TableUsedState
import org.babyfish.jimmer.sql.runtime.TupleCreator
import org.babyfish.jimmer.sql.runtime.TupleMapper
import java.sql.Connection
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier
import java.util.stream.Stream

open class MutableUpdateImpl :
    AbstractMutableStatementImpl,
    MutableUpdate {

    private val updateQuery: MutableRootQueryImpl<TableEx<*>>

    private val triggerIgnored: Boolean

    private val assignmentMap: MutableMap<Target, Expression<*>> = LinkedHashMap()

    private val assignmentStageTypes: MutableSet<ImmutableType> = LinkedHashSet()

    private var aliasSource: TableLikeImplementor<*>? = null

    private var typeMatchMode: TypeMatchMode = TypeMatchMode.AUTO

    private var jdbcOptions: JdbcOptions = JdbcOptions.EMPTY

    private var typeMatchPredicateApplied: Boolean = false

    private var primaryAssignmentStageType: ImmutableType? = null

    private val discriminatorPredicatePolicy: MutationQuerySupport.ImplicitDiscriminatorPredicatePolicy =
        object : MutationQuerySupport.ImplicitDiscriminatorPredicatePolicy {
            override fun shouldApply(table: TableImplementor<*>): Boolean =
                this@MutableUpdateImpl.discriminatorPolicyApply(table)
        }

    private fun discriminatorPolicyApply(table: TableImplementor<*>): Boolean =
        shouldApplyImplicitDiscriminatorPredicate(table)

    constructor(sqlClient: JSqlClientImplementor, immutableType: ImmutableType) :
        super(sqlClient, immutableType) {
        updateQuery = MutationQuerySupport.createUpdateQuery(
            sqlClient,
            immutableType,
            discriminatorPredicatePolicy
        )
        triggerIgnored = false
    }

    constructor(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        triggerIgnored: Boolean
    ) : super(sqlClient, immutableType) {
        updateQuery = MutationQuerySupport.createUpdateQuery(
            sqlClient,
            immutableType,
            discriminatorPredicatePolicy
        )
        this.triggerIgnored = triggerIgnored
    }

    constructor(sqlClient: JSqlClientImplementor, table: TableProxy<*>) :
        super(sqlClient, MutationQuerySupport.requireMutationTarget(table)) {
        updateQuery = MutationQuerySupport.createUpdateQuery(
            sqlClient,
            table,
            discriminatorPredicatePolicy
        )
        triggerIgnored = false
    }

    override fun <T : TableLike<*>> getTable(): T =
        updateQuery.getTable<T>()

    override val context: StatementContext
        get() = updateQuery.context

    override val parent: AbstractMutableStatementImpl?
        get() = null

    protected override fun shouldApplyImplicitDiscriminatorPredicate(
        table: TableImplementor<*>
    ): Boolean {
        val type = table.immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo != null && typeMatchPredicateApplied) {
            return false
        }
        return inheritanceInfo == null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.rootType === type
    }

    override fun setTypeMatchMode(mode: TypeMatchMode): MutableUpdateImpl {
        validateMutable()
        typeMatchMode = mode
        return this
    }

    override fun jdbcFetchSize(fetchSize: Int?): MutableUpdateImpl {
        validateMutable()
        JdbcOptionValidator.validateLocalFetchSize(fetchSize)
        jdbcOptions = jdbcOptions.fetchSize(fetchSize)
        return this
    }

    override fun jdbcQueryTimeout(queryTimeout: Int?): MutableUpdateImpl {
        validateMutable()
        JdbcOptionValidator.validateLocalQueryTimeout(queryTimeout)
        jdbcOptions = jdbcOptions.queryTimeout(queryTimeout)
        return this
    }

    @Suppress("UNCHECKED_CAST")
    override fun <X> set(path: PropExpression<X>, value: X): MutableUpdateImpl {
        if (value != null) {
            return set(path, Expression.value<X>(value))
        }
        return set(
            path,
            Expression.nullValue((path as ExpressionImplementor<X>).type)
        )
    }

    override fun <X> set(path: PropExpression<X>, value: Expression<X>): MutableUpdateImpl {
        validateMutable()
        val target = Target.of(path, sqlClient.metadataStrategy)
        if (target.table !== getTable<Table<*>>() &&
            target.table !== tableLikeImplementor &&
            sqlClient.triggerType != TriggerType.BINLOG_ONLY
        ) {
            throw IllegalArgumentException(
                "Only the primary table can be deleted when transaction trigger is supported"
            )
        }
        if (!target.prop.isColumnDefinition) {
            throw IllegalArgumentException("The assigned prop expression must be mapped by database columns")
        }
        validateJoinedInheritanceAssignment(target)
        val updateJoin = sqlClient.dialect.getUpdateJoin()
        val joinedTableUpdatable = updateJoin != null && updateJoin.isJoinedTableUpdatable()
        if (!joinedTableUpdatable &&
            target.table !== getTable<Table<*>>() &&
            target.table !== tableLikeImplementor
        ) {
            throw IllegalArgumentException(
                "The current dialect '" +
                    sqlClient.dialect.javaClass.name +
                    "' indicates that " +
                    "only the columns of current table can be updated"
            )
        }
        if (assignmentMap.put(target, value) != null) {
            throw IllegalStateException("Cannot update same column twice")
        }
        Literals.bind(value, path)
        return this
    }

    private fun validateJoinedInheritanceAssignment(target: Target) {
        val updateType = tableLikeImplementor.immutableType
        val inheritanceInfo = updateType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED) {
            return
        }
        val originalProp = target.prop.toOriginal()
        if (originalProp === inheritanceInfo.getDiscriminatorProp(updateType).toOriginal()) {
            throw IllegalArgumentException(
                "The discriminator property \"" +
                    target.prop +
                    "\" cannot be updated by createUpdate for joined inheritance type \"" +
                    updateType +
                    "\""
            )
        }
        val stageType = inheritanceInfo.getTableTypeForProp(originalProp, updateType)
        if (stageType == null) {
            throw IllegalArgumentException(
                "Cannot update property \"" +
                    target.prop +
                    "\" by createUpdate for joined inheritance type \"" +
                    updateType +
                    "\" because it does not belong to the inheritance path of \"" +
                    originalProp.declaringType +
                    "\""
            )
        }
        if (assignmentStageTypes.isNotEmpty() &&
            !assignmentStageTypes.contains(stageType) &&
            !isJoinedInheritanceMultiStageAssignmentSupported()
        ) {
            val strategy = sqlClient.metadataStrategy
            throw IllegalArgumentException(
                "Cannot update property \"" +
                    target.prop +
                    "\" by createUpdate for joined inheritance type \"" +
                    updateType +
                    "\" because all assignment targets must belong to the same physical table. " +
                    "Current assignment targets table \"" +
                    stageType.getTableName(strategy) +
                    "\" but previous assignments target table \"" +
                    primaryAssignmentStageType!!.getTableName(strategy) +
                    "\". Updating columns in multiple database tables by one createUpdate " +
                    "for joined inheritance requires a dialect that supports multi-table update assignment"
            )
        }
        assignmentStageTypes.add(stageType)
        val primaryStageType = primaryAssignmentStageType
        if (primaryStageType == null || stageType.isAssignableFrom(primaryStageType)) {
            primaryAssignmentStageType = stageType
        }
    }

    private fun isJoinedInheritanceMultiStageAssignmentSupported(): Boolean {
        val updateJoin = sqlClient.dialect.getUpdateJoin()
        return updateJoin != null &&
            updateJoin.isJoinedTableUpdatable() &&
            updateJoin.getFrom() == UpdateJoin.From.UNNECESSARY
    }

    override fun where(vararg predicates: Predicate?): MutableUpdateImpl {
        updateQuery.where(*predicates)
        return this
    }

    override fun whereByFilter(
        tableImplementor: TableImplementor<*>,
        predicates: List<@JvmSuppressWildcards Predicate>
    ) {
        updateQuery.whereByFilter(tableImplementor, predicates)
    }

    protected override fun onFrozen(astContext: AstContext) {
        applyTypeMatchPredicate()
        updateQuery.freeze(astContext)
    }

    private fun applyTypeMatchPredicate() {
        if (typeMatchPredicateApplied) {
            return
        }
        typeMatchPredicateApplied = true
        val table = tableLikeImplementor
        val type = table.immutableType
        val inheritanceInfo = type.inheritanceInfo ?: return
        val resolvedMode = TypeMatchModes.resolve(type, typeMatchMode)
        if (resolvedMode == TypeMatchMode.EXACT && !type.isInstantiable) {
            throw ExecutionException(
                "Cannot update inheritance entity type \"" +
                    type +
                    "\" exactly because it is abstract. Update an instantiable type or use " +
                    TypeMatchMode.POLYMORPHIC +
                    " type match mode."
            )
        }
        if (!isTypeMatchPredicateRequired(inheritanceInfo, type, resolvedMode)) {
            return
        }
        val matchedTypes = matchedTypes(inheritanceInfo, type, resolvedMode)
        val values = InheritanceMutationUtils.discriminatorValues(inheritanceInfo, matchedTypes)
        if (values.isEmpty()) {
            return
        }
        val expr: PropExpression<Any?> =
            table.get<Any?>(inheritanceInfo.getDiscriminatorProp(type), false)
        where(if (values.size == 1) expr.eq(values[0]) else expr.`in`(values))
    }

    private fun isTypeMatchPredicateRequired(
        inheritanceInfo: InheritanceInfo,
        type: ImmutableType,
        resolvedMode: TypeMatchMode
    ): Boolean {
        if (type === inheritanceInfo.rootType) {
            return resolvedMode == TypeMatchMode.EXACT
        }
        if (inheritanceInfo.strategy == InheritanceType.SINGLE_TABLE) {
            return true
        }
        if (physicalUpdateType() !== type) {
            return true
        }
        if (resolvedMode == TypeMatchMode.POLYMORPHIC) {
            return false
        }
        return inheritanceInfo.getConcreteTypes(type).size > 1
    }

    private fun matchedTypes(
        inheritanceInfo: InheritanceInfo,
        type: ImmutableType,
        resolvedMode: TypeMatchMode
    ): Collection<ImmutableType> {
        if (resolvedMode == TypeMatchMode.EXACT) {
            return listOf(type)
        }
        val types = inheritanceInfo.getConcreteTypes(type)
        if (types.isEmpty()) {
            throw ExecutionException(
                "Cannot update inheritance entity type \"" +
                    type +
                    "\" polymorphically because it has no instantiable type"
            )
        }
        return types
    }

    override fun execute(con: Connection?): Int =
        sqlClient.connectionManager.execute(con) { connection ->
            executeImpl(connection)
        }

    override fun <R> returning(selection: Selection<R>): SelectionExecutable<R> =
        returning<R>(listOf(selection), null)

    override fun <T1, T2> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>
    ): SelectionExecutable<Tuple2<T1, T2>> =
        returning<Tuple2<T1, T2>>(listOf(selection1, selection2), null)

    override fun <T1, T2, T3> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>
    ): SelectionExecutable<Tuple3<T1, T2, T3>> =
        returning<Tuple3<T1, T2, T3>>(listOf(selection1, selection2, selection3), null)

    override fun <T1, T2, T3, T4> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>
    ): SelectionExecutable<Tuple4<T1, T2, T3, T4>> =
        returning<Tuple4<T1, T2, T3, T4>>(
            listOf(selection1, selection2, selection3, selection4),
            null
        )

    override fun <T1, T2, T3, T4, T5> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>
    ): SelectionExecutable<Tuple5<T1, T2, T3, T4, T5>> =
        returning<Tuple5<T1, T2, T3, T4, T5>>(
            listOf(selection1, selection2, selection3, selection4, selection5),
            null
        )

    override fun <T1, T2, T3, T4, T5, T6> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>
    ): SelectionExecutable<Tuple6<T1, T2, T3, T4, T5, T6>> =
        returning<Tuple6<T1, T2, T3, T4, T5, T6>>(
            listOf(selection1, selection2, selection3, selection4, selection5, selection6),
            null
        )

    override fun <T1, T2, T3, T4, T5, T6, T7> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>
    ): SelectionExecutable<Tuple7<T1, T2, T3, T4, T5, T6, T7>> =
        returning<Tuple7<T1, T2, T3, T4, T5, T6, T7>>(
            listOf(selection1, selection2, selection3, selection4, selection5, selection6, selection7),
            null
        )

    override fun <T1, T2, T3, T4, T5, T6, T7, T8> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>
    ): SelectionExecutable<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> =
        returning<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>(
            listOf(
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
        )

    override fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> returning(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>,
        selection9: Selection<T9>
    ): SelectionExecutable<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> =
        returning<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>(
            listOf(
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
        )

    override fun <R> returning(mapper: TupleMapper<R>): SelectionExecutable<R> =
        returning<R>(mapper.getSelections(), mapper)

    private fun <R> returning(
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?
    ): SelectionExecutable<R> {
        validateMutable()
        if (selections.isEmpty()) {
            throw IllegalArgumentException("The update-returning selection list cannot be empty")
        }
        return UpdateSelectionExecutable(selections, tupleCreator, jdbcOptions)
    }

    private fun executeImpl(con: Connection): Int {
        if (assignmentMap.isEmpty()) {
            return 0
        }
        if (sqlClient.isTargetTransferable) {
            Executor.validateMutationConnection(con)
        }
        val builder = createFilteredBuilder()
        if (!triggerIgnored && sqlClient.triggerType != TriggerType.BINLOG_ONLY) {
            return executeWithTrigger(builder, con)
        }
        renderTo(builder)
        return executeUpdateSql(builder, con)
    }

    private fun <R> executeReturningImpl(
        con: Connection,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions
    ): List<R> {
        if (assignmentMap.isEmpty()) {
            return emptyList()
        }
        val dialect = sqlClient.dialect
        if (!dialect.isUpdateReturningSupported()) {
            throw ExecutionException(
                "The update-returning statement is not supported by \"" +
                    dialect.javaClass.name +
                    "\""
            )
        }
        if (sqlClient.isTargetTransferable) {
            Executor.validateMutationConnection(con)
        }
        val builder = createFilteredBuilder()
        if (!triggerIgnored && sqlClient.triggerType != TriggerType.BINLOG_ONLY) {
            return executeReturningWithTrigger(builder, con, selections, tupleCreator, jdbcOptions)
        }
        renderReturningTo(builder, null, selections)
        return executeReturningSql(builder, con, selections, tupleCreator, jdbcOptions)
    }

    private fun <R> streamReturningImpl(
        con: Connection?,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions
    ): Stream<R> {
        if (assignmentMap.isEmpty()) {
            return Stream.empty()
        }
        val dialect = sqlClient.dialect
        if (!dialect.isUpdateReturningSupported()) {
            throw ExecutionException(
                "The update-returning statement is not supported by \"" +
                    dialect.javaClass.name +
                    "\""
            )
        }
        val builder = createFilteredBuilder()
        if (!triggerIgnored && sqlClient.triggerType != TriggerType.BINLOG_ONLY) {
            return streamReturningWithTrigger(builder, con, selections, tupleCreator, jdbcOptions)
        }
        renderReturningTo(builder, null, selections)
        return streamReturningSql(builder, con, selections, tupleCreator, jdbcOptions, null)
    }

    private fun <R> executeReturningWithTrigger(
        builder: SqlBuilder,
        con: Connection,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions
    ): List<R> {
        val oldRowMap = selectRowsForTrigger(builder, con)
        if (oldRowMap.isEmpty()) {
            return emptyList()
        }
        val newBuilder = SqlBuilder(AstContext(sqlClient))
        renderReturningTo(newBuilder, oldRowMap.keys, selections)
        val rows = executeReturningSql(newBuilder, con, selections, tupleCreator, jdbcOptions)
        if (rows.isNotEmpty()) {
            submitTrigger(con, oldRowMap)
        }
        return rows
    }

    private fun <R> streamReturningWithTrigger(
        builder: SqlBuilder,
        con: Connection?,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions
    ): Stream<R> {
        val scope = sqlClient.connectionManager.open(con)
        val actualCon = scope.connection()
        try {
            if (sqlClient.isTargetTransferable) {
                Executor.validateMutationConnection(actualCon)
            }
            val oldRowMap = selectRowsForTrigger(builder, actualCon)
            if (oldRowMap.isEmpty()) {
                scope.close()
                return Stream.empty()
            }
            val newBuilder = SqlBuilder(AstContext(sqlClient))
            renderReturningTo(newBuilder, oldRowMap.keys, selections)
            return streamReturningSql(
                newBuilder,
                actualCon,
                existingScopeConnectionManager(scope),
                selections,
                tupleCreator,
                jdbcOptions,
                Runnable { submitTrigger(actualCon, oldRowMap) },
                null
            )
        } catch (ex: RuntimeException) {
            scope.close()
            throw ex
        } catch (ex: Error) {
            scope.close()
            throw ex
        }
    }

    private fun <R> executeReturningSql(
        builder: SqlBuilder,
        con: Connection,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions
    ): List<R> {
        val sqlResult = builder.build()
        return Selectors.select(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            purpose,
            jdbcOptions
        )
    }

    private fun <R> streamReturningSql(
        builder: SqlBuilder,
        con: Connection?,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions,
        beforeClose: Runnable?
    ): Stream<R> {
        val sqlResult = builder.build()
        return Selectors.stream(
            sqlClient,
            sqlClient.connectionManager,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            purpose,
            jdbcOptions,
            beforeClose,
            if (sqlClient.isTargetTransferable) {
                Consumer { connection -> Executor.validateMutationConnection(connection) }
            } else {
                null
            }
        )
    }

    private fun <R> streamReturningSql(
        builder: SqlBuilder,
        con: Connection?,
        connectionManager: ConnectionManager,
        selections: List<Selection<*>>,
        tupleCreator: TupleCreator<R>?,
        jdbcOptions: JdbcOptions,
        beforeClose: Runnable?,
        connectionValidator: Consumer<Connection>?
    ): Stream<R> {
        val sqlResult = builder.build()
        return Selectors.stream(
            sqlClient,
            connectionManager,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            selections,
            tupleCreator,
            purpose,
            jdbcOptions,
            beforeClose,
            connectionValidator
        )
    }

    private fun existingScopeConnectionManager(
        scope: ConnectionManager.ConnectionScope
    ): ConnectionManager =
        object : ConnectionManager {
            override fun <R> execute(
                con: Connection?,
                block: Function<Connection, R>
            ): R = block.apply(scope.connection())

            override fun open(con: Connection?): ConnectionManager.ConnectionScope = scope
        }

    private fun createFilteredBuilder(): SqlBuilder {
        val builder = SqlBuilder(AstContext(sqlClient))
        updateQuery.applyVirtualPredicates(builder.astContext)
        updateQuery.applyGlobalFilters(builder.astContext, FilterLevel.DEFAULT, null)
        return builder
    }

    private fun executeUpdateSql(builder: SqlBuilder, con: Connection): Int {
        val sqlResult = builder.build()
        return sqlClient.executor.execute(
            Executor.Args<Int>(
                sqlClient,
                con,
                sqlResult._1,
                sqlResult._2,
                sqlResult._3,
                purpose,
                null,
                null
            ) { stmt, _ -> stmt.executeUpdate() }
        )
    }

    private fun executeWithTrigger(builder: SqlBuilder, con: Connection): Int {
        val oldRowMap = selectRowsForTrigger(builder, con)
        if (oldRowMap.isEmpty()) {
            return 0
        }
        val newBuilder = SqlBuilder(AstContext(sqlClient))
        renderTo(newBuilder, oldRowMap.keys)
        val affectRowCount = executeUpdateSql(newBuilder, con)
        if (affectRowCount == 0) {
            return 0
        }
        submitTrigger(con, oldRowMap)
        return affectRowCount
    }

    private fun selectRowsForTrigger(
        builder: SqlBuilder,
        con: Connection
    ): Map<Any?, ImmutableSpi> {
        renderAsSelect(builder, null)
        val rows = selectRows(builder, con)
        if (rows.isEmpty()) {
            return emptyMap()
        }
        val idPropId = this.getTable<Table<*>>().immutableType.idProp!!.id
        val rowMap = HashMap<Any?, ImmutableSpi>((rows.size * 4 + 2) / 3)
        for (row in rows) {
            rowMap[row.__get(idPropId)] = row
        }
        return rowMap
    }

    private fun submitTrigger(con: Connection, oldRowMap: Map<Any?, ImmutableSpi>) {
        val builder = SqlBuilder(AstContext(sqlClient))
        renderAsSelect(builder, oldRowMap.keys)
        val changedRows = selectRows(builder, con)
        val idPropId = this.getTable<Table<*>>().immutableType.idProp!!.id
        val trigger = MutationTrigger()
        for (changedRow in changedRows) {
            val row = oldRowMap[changedRow.__get(idPropId)]
            if (!row!!.__equals(changedRow, true)) {
                trigger.modifyEntityTable(row, changedRow)
            }
        }
        trigger.submit(sqlClient, con)
    }

    private fun selectRows(builder: SqlBuilder, con: Connection): List<ImmutableSpi> {
        val sqlResult = builder.build()
        return Selectors.select(
            sqlClient,
            con,
            sqlResult._1,
            sqlResult._2,
            sqlResult._3,
            listOf(this.getTable<Table<*>>()),
            null,
            ExecutionPurpose.UPDATE
        )
    }

    fun accept(visitor: AstVisitor) {
        accept(visitor, true)
    }

    fun renderTo(builder: SqlBuilder) {
        renderTo(builder, null)
    }

    private fun renderReturningTo(
        builder: SqlBuilder,
        ids: Collection<Any?>?,
        selections: List<Selection<*>>
    ) {
        sqlClient.dialect.updateReturning(
            UpdateReturningContextImpl(builder, ids, selections)
        )
    }

    fun shareRootAliasWith(source: TableLikeImplementor<*>) {
        aliasSource = source
    }

    override val tableLikeImplementor: TableImplementor<*>
        get() = updateQuery.tableLikeImplementor as TableImplementor<*>

    fun wrappedQuery(): AbstractMutableStatementImpl = updateQuery

    private fun physicalUpdateType(): ImmutableType =
        primaryAssignmentStageType ?: tableLikeImplementor.immutableType

    private fun isJoinedTypeBranchUpdate(): Boolean {
        val table = tableLikeImplementor
        return table.isJoinedTypeBranchRoot() && physicalUpdateType() === table.immutableType
    }

    private fun accept(visitor: AstVisitor, visitAssignments: Boolean) {
        val astContext = visitor.astContext
        freeze(astContext)
        astContext.pushStatement(updateQuery)
        visitor.visitStatement(this)
        try {
            if (visitAssignments) {
                for ((target, expression) in assignmentMap) {
                    (target.expr as Ast).accept(visitor)
                    (expression as Ast).accept(visitor)
                }
            }
            for (predicate in updateQuery.unfrozenPredicates()) {
                (predicate as Ast).accept(visitor)
            }
        } finally {
            astContext.popStatement()
        }
    }

    private fun addAlias(builder: SqlBuilder) {
        if (sqlClient.dialect.isUpdateNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(MutationRender.alias(builder, tableLikeImplementor))
    }

    private fun renderTo(builder: SqlBuilder, ids: Collection<Any?>?) {
        renderTo(builder, ids, null)
    }

    private fun updateSetters(
        builder: SqlBuilder,
        joinedTypeStageJoinRequired: Boolean,
        physicalType: ImmutableType,
        joinedTypeStageAliasMap: Map<ImmutableType, String>
    ) {
        builder.enter(AbstractSqlBuilder.ScopeType.SET)
        renderAssignments(builder, joinedTypeStageJoinRequired, physicalType, joinedTypeStageAliasMap)
        builder.leave()
    }

    private fun renderTo(
        builder: SqlBuilder,
        ids: Collection<Any?>?,
        returningSelections: List<Selection<*>>?
    ) {
        val astContext = builder.astContext
        astContext.pushStatement(updateQuery)
        var joinedTypeBranchUpdatePushed = false
        try {
            val table = tableLikeImplementor
            val physicalType = physicalUpdateType()
            val dialect = sqlClient.dialect
            val updateJoin = dialect.getUpdateJoin()
            val visitor = VisitorImpl(
                builder.astContext,
                if (updateJoin != null) dialect else null
            )
            this.accept(visitor)
            val tableUsages = visitor.toTableUsages()
            tableUsages.applyUsedStatesTo(astContext)
            tableUsages.allocateAndBindAliases(astContext)
            visitor.applyJoinedTypeStageTablesTo(astContext)
            val joinedTypeStageTypes = joinedTypeStageTypes(visitor)
            var joinedTypeStageAliasMap =
                this.joinedTypeStageAliasMap(builder, joinedTypeStageTypes, physicalType)
            var idSubQueryStageAliasMap: Map<ImmutableType, String> = emptyMap()
            val usedChild = MutationJoinRenderSupport.hasUsedChild(table, astContext)
            var joinedTypeStageJoinRequired = joinedTypeStageAliasMap.isNotEmpty()
            val idSubQueryRequired =
                ids == null &&
                    updateJoin == null &&
                    (joinedTypeStageJoinRequired || usedChild)
            val rootType = table.immutableType.inheritanceInfo?.rootType
            if (idSubQueryRequired) {
                if (!dialect.isTableOfSubQueryMutable()) {
                    throw ExecutionException(
                        "Table joins for update statement is forbidden by the current dialect, " +
                            "and the current dialect does not support using the updated table in a subquery. " +
                            "Cannot render portable id-subquery update for \"" +
                            table.immutableType +
                            "\""
                    )
                }
                if (assignmentSourceRequiresExtraTable()) {
                    throw ExecutionException(
                        "Table joins for update statement is forbidden by the current dialect, " +
                            "but an assignment value of update statement for \"" +
                            table.immutableType +
                            "\" requires another table. Portable id-subquery update can only move " +
                            "predicate joins into the id subquery, not assignment value joins."
                    )
                }
                val subQueryBaseType = rootType ?: table.immutableType
                idSubQueryStageAliasMap =
                    this.joinedTypeStageAliasMap(builder, joinedTypeStageTypes, subQueryBaseType)
                joinedTypeStageAliasMap =
                    this.joinedTypeStageAliasMap(builder, assignmentStageTypes, physicalType)
                joinedTypeStageJoinRequired = joinedTypeStageAliasMap.isNotEmpty()
            }
            if (joinedTypeStageJoinRequired &&
                updateJoin != null &&
                updateJoin.getFrom() == UpdateJoin.From.AS_ROOT
            ) {
                throw ExecutionException(
                    "The current dialect renders update joins from the root table, " +
                        "but joined inheritance update for \"" +
                        table.immutableType +
                        "\" requires separate inheritance stage aliases"
                )
            }
            aliasSource?.let { source ->
                astContext.tableAliasScope!!.bindAlias(
                    source.realTable(astContext),
                    tableLikeImplementor.realTable(astContext)
                )
            }
            if (!idSubQueryRequired &&
                table.isJoinedTypeBranchRoot() &&
                (physicalType !== table.immutableType ||
                    isJoinedTypeBranchUpdate() ||
                    joinedTypeStageJoinRequired)
            ) {
                astContext.pushJoinedTypeBranchUpdate(
                    table,
                    physicalType,
                    if (rootType != null) joinedTypeStageAliasMap[rootType] else null,
                    joinedTypeStageAliasMap
                )
                joinedTypeBranchUpdatePushed = true
            }
            builder.sql("update")
            if (dialect.isUpdateAliasRequired()) {
                // SQL Server: update alias SET ... from TABLE alias WHERE ...
                // Alias comes right after UPDATE keyword, before SET clause
                addAlias(builder)
                updateSetters(
                    builder,
                    joinedTypeStageJoinRequired,
                    physicalType,
                    joinedTypeStageAliasMap
                )
                builder.sql(" from")
            }
            builder.sql(" ")
            builder.sql(physicalType.getTableName(sqlClient.metadataStrategy))
            addAlias(builder)
            if (updateJoin != null && updateJoin.getFrom() == UpdateJoin.From.UNNECESSARY) {
                renderJoinedTypeStageJoins(builder, physicalType, joinedTypeStageAliasMap)
                for (child in table.realTable(astContext)) {
                    child.renderTo(builder, false)
                }
            }
            if (!dialect.isUpdateAliasRequired()) {
                updateSetters(
                    builder,
                    joinedTypeStageJoinRequired,
                    physicalType,
                    joinedTypeStageAliasMap
                )
            }
            renderTables(builder, physicalType, joinedTypeStageAliasMap)
            renderDeeperJoins(builder)
            renderWhereClause(
                builder,
                true,
                ids,
                physicalType,
                joinedTypeStageAliasMap,
                idSubQueryStageAliasMap,
                idSubQueryRequired
            )
            if (returningSelections != null) {
                builder.sql(" returning ")
                renderReturningSelections(builder, returningSelections, physicalType, true)
            }
        } finally {
            if (joinedTypeBranchUpdatePushed) {
                astContext.popJoinedTypeBranchUpdate()
            }
            astContext.popStatement()
        }
    }

    private fun renderAsSelect(builder: SqlBuilder, ids: Collection<Any?>?) {
        val astContext = builder.astContext
        astContext.pushStatement(updateQuery)
        try {
            val visitor = VisitorImpl(builder.astContext, null)
            accept(visitor, false)
            val tableUsages = visitor.toTableUsages()
            tableUsages.applyUsedStatesTo(astContext)
            tableUsages.allocateAndBindAliases(astContext)
            visitor.applyJoinedTypeStageTablesTo(astContext)
            val table = tableLikeImplementor
            val strategy = builder.astContext.sqlClient.metadataStrategy
            builder.enter(AbstractSqlBuilder.ScopeType.SELECT)
            for (prop in table.immutableType.selectableProps.values) {
                builder.separator().definition(
                    MutationRender.alias(builder, table),
                    prop.getStorage<ColumnDefinition>(strategy)!!
                )
            }
            builder.leave()
            if (ids != null) {
                builder
                    .from()
                    .sql(table.immutableType.getTableName(strategy))
                addAlias(builder)
                builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
                NativePredicates.renderPredicates(
                    false,
                    MutationRender.alias(builder, table),
                    table.immutableType.idProp!!.getStorage<ColumnDefinition>(strategy)!!,
                    ids,
                    builder
                )
                builder.leave()
            } else {
                table.renderTo(builder)
                renderWhereClause(
                    builder,
                    false,
                    null,
                    null,
                    emptyMap(),
                    emptyMap(),
                    false
                )
            }
        } finally {
            astContext.popStatement()
        }
    }

    private fun renderAssignments(
        builder: SqlBuilder,
        joinedTypeStageJoinRequired: Boolean,
        physicalType: ImmutableType,
        joinedTypeStageAliasMap: Map<ImmutableType, String>
    ) {
        val table = tableLikeImplementor
        val updateJoin = sqlClient.dialect.getUpdateJoin()
        val withTargetPrefix =
            updateJoin != null &&
                updateJoin.isJoinedTableUpdatable() &&
                (MutationJoinRenderSupport.hasUsedChild(table, builder.astContext) ||
                    joinedTypeStageJoinRequired)
        for ((target, expression) in assignmentMap) {
            builder.separator()
            renderTarget(
                builder,
                target,
                withTargetPrefix,
                physicalType,
                joinedTypeStageAliasMap
            )
            builder.sql(" = ")
            renderAssignmentSource(expression, target.expr.deepestProp, builder)
        }
    }

    private fun renderAssignmentSource(
        source: Expression<*>,
        prop: ImmutableProp,
        builder: SqlBuilder
    ) {
        if (source is LiteralExpressionImplementor<*>) {
            val value = source.getValue()
            builder.variable(Variables.process(value, prop, builder.astContext.sqlClient))
        } else {
            (source as Ast).renderTo(builder)
        }
    }

    private fun renderTarget(
        builder: SqlBuilder,
        target: Target,
        withPrefix: Boolean,
        physicalType: ImmutableType,
        joinedTypeStageAliasMap: Map<ImmutableType, String>
    ) {
        val strategy = sqlClient.metadataStrategy
        val definition: ColumnDefinition
        if (target.prop.isEmbedded(EmbeddedLevel.REFERENCE)) {
            val name = target.expr.getPartial(strategy)!!.name(0)
            val joinColumns = target.prop.getStorage<MultipleJoinColumns>(strategy)!!
            definition = SingleColumn(
                joinColumns.name(joinColumns.referencedIndex(name)),
                joinColumns.isForeignKey,
                null,
                null
            )
        } else if (target.prop.isReference(TargetLevel.ENTITY)) {
            definition = target.prop.getStorage<ColumnDefinition>(strategy)!!
        } else {
            val partial = target.expr.getPartial(strategy)
            definition = partial ?: target.prop.getStorage<ColumnDefinition>(strategy)!!
        }
        builder.definition(
            if (withPrefix) {
                assignmentTargetAlias(builder, target, physicalType, joinedTypeStageAliasMap)
            } else {
                null
            },
            definition
        )
    }

    private fun assignmentTargetAlias(
        builder: SqlBuilder,
        target: Target,
        physicalType: ImmutableType,
        joinedTypeStageAliasMap: Map<ImmutableType, String>
    ): String? {
        val table = tableLikeImplementor
        if (table.isJoinedTypeBranchRoot()) {
            val stageType = table.immutableType
                .inheritanceInfo!!
                .getTableTypeForProp(target.prop, table.immutableType)
            if (stageType != null && stageType !== physicalType) {
                return joinedTypeStageAliasMap[stageType]
            }
        }
        return MutationRender.alias(
            builder,
            TableProxies.resolve(target.table, builder.astContext)
        )
    }

    private fun renderTables(
        builder: SqlBuilder,
        physicalType: ImmutableType?,
        joinedTypeStageAliasMap: Map<ImmutableType, String>
    ) {
        val table = tableLikeImplementor
        val joinedTypeStageJoinRequired = joinedTypeStageAliasMap.isNotEmpty()
        val usedChild = MutationJoinRenderSupport.hasUsedChild(table, builder.astContext)
        if (joinedTypeStageJoinRequired || usedChild) {
            val updateJoin = sqlClient.dialect.getUpdateJoin() ?: return
            when (updateJoin.getFrom()) {
                UpdateJoin.From.AS_ROOT -> table.renderTo(builder)
                UpdateJoin.From.AS_JOIN -> {
                    builder.from().enter(AbstractSqlBuilder.ScopeType.COMMA)
                    renderJoinedTypeStageFroms(builder, physicalType, joinedTypeStageAliasMap)
                    MutationJoinRenderSupport.renderUsedJoinsAsFrom(builder, table)
                    builder.leave()
                }
                else -> {}
            }
        }
    }

    private fun renderDeeperJoins(builder: SqlBuilder) {
        val table = tableLikeImplementor
        val updateJoin = sqlClient.dialect.getUpdateJoin()
        if (updateJoin != null &&
            updateJoin.getFrom() == UpdateJoin.From.AS_JOIN &&
            MutationJoinRenderSupport.hasUsedChild(table, builder.astContext)
        ) {
            MutationJoinRenderSupport.renderDeeperJoinsAsFrom(builder, table)
        }
    }

    private fun renderWhereClause(
        builder: SqlBuilder,
        forUpdate: Boolean,
        ids: Collection<Any?>?,
        physicalType: ImmutableType?,
        joinedTypeStageAliasMap: Map<ImmutableType, String>,
        idSubQueryStageAliasMap: Map<ImmutableType, String>,
        idSubQueryRequired: Boolean
    ) {
        val table = tableLikeImplementor
        val updateJoin = sqlClient.dialect.getUpdateJoin()

        val hasJoinedTypeStageCondition =
            forUpdate &&
                updateJoin != null &&
                updateJoin.getFrom() == UpdateJoin.From.AS_JOIN &&
                joinedTypeStageAliasMap.isNotEmpty()

        val hasTableCondition =
            forUpdate &&
                updateJoin != null &&
                updateJoin.getFrom() == UpdateJoin.From.AS_JOIN &&
                MutationJoinRenderSupport.hasUsedChild(table, builder.astContext)

        if (!hasJoinedTypeStageCondition &&
            !hasTableCondition &&
            ids == null &&
            !idSubQueryRequired &&
            !updateQuery.unfrozenPredicates().iterator().hasNext()
        ) {
            return
        }

        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        if (ids != null) {
            NativePredicates.renderPredicates(
                false,
                MutationRender.alias(builder, table),
                table.immutableType.idProp!!
                    .getStorage<ColumnDefinition>(sqlClient.metadataStrategy)!!,
                ids,
                builder
            )
        }
        if (idSubQueryRequired) {
            builder.separator()
            if (physicalType == null) {
                throw AssertionError(
                    "Internal bug: physical update type must be specified for id subquery"
                )
            }
            MutationQuerySupport.renderIdInSubQuery(
                builder,
                updateQuery,
                table,
                physicalType,
                idSubQueryStageAliasMap
            )
        }
        if (hasJoinedTypeStageCondition) {
            renderJoinedTypeStageConditions(builder, physicalType, joinedTypeStageAliasMap)
        }
        if (hasTableCondition) {
            MutationJoinRenderSupport.renderUsedJoinConditions(builder, table)
        }
        if (ids == null && !idSubQueryRequired) {
            val predicate = updateQuery.getPredicate(builder.astContext)
            if (predicate != null) {
                builder.separator()
                (predicate as Ast).renderTo(builder)
            }
        }
        builder.leave()
    }

    private fun assignmentSourceRequiresExtraTable(): Boolean {
        val astContext = AstContext(sqlClient)
        val table = tableLikeImplementor
        val visitor = VisitorImpl(astContext, null)
        astContext.pushStatement(updateQuery)
        try {
            for (expression in assignmentMap.values) {
                (expression as Ast).accept(visitor)
            }
        } finally {
            astContext.popStatement()
        }
        return visitor.joinedTypeStageTypes().isNotEmpty() ||
            MutationJoinRenderSupport.hasUsedChild(table, astContext)
    }

    private fun joinedTypeStageAliasMap(
        builder: SqlBuilder,
        stageTypes: Collection<ImmutableType>,
        physicalType: ImmutableType
    ): Map<ImmutableType, String> {
        if (stageTypes.isEmpty()) {
            return emptyMap()
        }
        val table = tableLikeImplementor
        val aliasMap = LinkedHashMap<ImmutableType, String>()
        for (stageType in stageTypes) {
            if (stageType !== physicalType) {
                aliasMap[stageType] = joinedTypeStageAlias(builder, table, stageType, physicalType)
            }
        }
        return aliasMap
    }

    private fun joinedTypeStageTypes(visitor: VisitorImpl): Collection<ImmutableType> {
        if (assignmentStageTypes.isEmpty()) {
            return visitor.joinedTypeStageTypes()
        }
        val stageTypes = LinkedHashSet<ImmutableType>(assignmentStageTypes)
        stageTypes.addAll(visitor.joinedTypeStageTypes())
        return stageTypes
    }

    private fun joinedTypeStageAlias(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        stageType: ImmutableType,
        physicalType: ImmutableType
    ): String =
        MutationJoinRenderSupport.joinedTypeStageAlias(builder, table, stageType, physicalType)

    private fun renderJoinedTypeStageJoins(
        builder: SqlBuilder,
        physicalType: ImmutableType,
        aliasMap: Map<ImmutableType, String>
    ) {
        val table = tableLikeImplementor
        for ((stageType, stageAlias) in aliasMap) {
            MutationJoinRenderSupport.renderJoinedTypeStageJoin(
                builder,
                table,
                physicalType,
                stageType,
                stageAlias
            )
        }
    }

    private fun renderJoinedTypeStageFroms(
        builder: SqlBuilder,
        physicalType: ImmutableType?,
        aliasMap: Map<ImmutableType, String>
    ) {
        for ((stageType, stageAlias) in aliasMap) {
            builder.separator()
            MutationJoinRenderSupport.renderJoinedTypeStageFrom(builder, stageType, stageAlias)
        }
    }

    private fun renderJoinedTypeStageConditions(
        builder: SqlBuilder,
        physicalType: ImmutableType?,
        aliasMap: Map<ImmutableType, String>
    ) {
        if (physicalType == null) {
            return
        }
        val table = tableLikeImplementor
        for ((stageType, stageAlias) in aliasMap) {
            builder.separator()
            MutationJoinRenderSupport.renderJoinedTypeStageCondition(
                builder,
                table,
                physicalType,
                stageType,
                stageAlias
            )
        }
    }

    private fun renderReturningSelections(
        builder: SqlBuilder,
        selections: List<Selection<*>>,
        physicalType: ImmutableType,
        withPrefix: Boolean
    ) {
        builder.enter(AbstractSqlBuilder.ScopeType.COMMA)
        try {
            for (selection in selections) {
                builder.separator()
                val propExpression = returningPropExpression(
                    builder.astContext,
                    selection,
                    physicalType
                )
                if (withPrefix) {
                    propExpression.renderTo(builder, true)
                } else {
                    renderReturningColumnWithoutPrefix(builder, propExpression)
                }
            }
        } finally {
            builder.leave()
        }
    }

    private fun returningPropExpression(
        astContext: AstContext,
        selection: Selection<*>,
        physicalType: ImmutableType
    ): PropExpressionImplementor<*> {
        val ast = Ast.from(selection, astContext)
        if (ast !is PropExpressionImplementor<*>) {
            throw IllegalArgumentException(
                "The update-returning selection \"" +
                    selection +
                    "\" is not supported. Only column property selections of the updated table are supported."
            )
        }
        val propExpression = ast
        val selectionTable = propExpression.table
        if (selectionTable !== getTable<Table<*>>() &&
            selectionTable !== tableLikeImplementor
        ) {
            throw IllegalArgumentException(
                "The update-returning selection \"" +
                    selection +
                    "\" is not supported because it does not belong to the updated table \"" +
                    tableLikeImplementor.immutableType +
                    "\""
            )
        }
        val prop = propExpression.prop
        if (!prop.isColumnDefinition) {
            throw IllegalArgumentException(
                "The update-returning selection \"" +
                    selection +
                    "\" is not supported because property \"" +
                    prop +
                    "\" is not mapped by physical columns"
            )
        }
        validateReturningStage(prop, physicalType)
        return propExpression
    }

    private fun validateReturningStage(prop: ImmutableProp, physicalType: ImmutableType) {
        val table = tableLikeImplementor
        val updateType = table.immutableType
        val inheritanceInfo = updateType.inheritanceInfo
        if (inheritanceInfo == null || inheritanceInfo.strategy != InheritanceType.JOINED) {
            return
        }
        if (assignmentStageTypes.size > 1) {
            throw IllegalArgumentException(
                "The update-returning statement for joined inheritance type \"" +
                    updateType +
                    "\" cannot be used when assignments target multiple physical tables"
            )
        }
        val originalProp = prop.toOriginal()
        val stageType = if (originalProp.isId) {
            physicalType
        } else {
            inheritanceInfo.getTableTypeForProp(originalProp, updateType)
        }
        if (stageType !== physicalType) {
            val strategy = sqlClient.metadataStrategy
            throw IllegalArgumentException(
                "The update-returning property \"" +
                    prop +
                    "\" must belong to the same physical table as the update target. " +
                    "The property belongs to table \"" +
                    (if (stageType != null) {
                        stageType.getTableName(strategy)
                    } else {
                        originalProp.declaringType.getTableName(strategy)
                    }) +
                    "\" but the update target table is \"" +
                    physicalType.getTableName(strategy) +
                    "\""
            )
        }
    }

    private fun renderReturningColumnWithoutPrefix(
        builder: SqlBuilder,
        propExpression: PropExpressionImplementor<*>
    ) {
        val strategy = sqlClient.metadataStrategy
        val partial = propExpression.getPartial(strategy)
        val tableSelection = TableProxies.resolve(
            propExpression.table,
            builder.astContext
        )
        tableSelection.renderSelection(
            propExpression.prop,
            propExpression.isRawId,
            builder,
            if (propExpression.path != null) partial else null,
            false
        )
    }

    private class Target(
        val table: Table<*>,
        val prop: ImmutableProp,
        expr: PropExpression<*>
    ) {

        val expr: PropExpressionImplementor<*> = expr as PropExpressionImplementor<*>

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other == null || javaClass != other.javaClass) {
                return false
            }
            val target = other as Target
            return expr == target.expr
        }

        override fun hashCode(): Int = expr.hashCode()

        companion object {

            fun of(expr: PropExpression<*>, strategy: MetadataStrategy): Target {
                val implementor = expr as PropExpressionImplementor<*>
                val partial = implementor.getPartial(strategy)
                if (partial != null && partial.isEmbedded) {
                    throw IllegalArgumentException(
                        "The property \"" +
                            implementor +
                            "\" is embedded, it cannot be used as the assignment target of update statement"
                    )
                }
                val targetTable = implementor.table
                val parent: Table<*>?
                val prop: ImmutableProp?
                if (targetTable is TableImplementor<*>) {
                    parent = targetTable.parent
                    prop = targetTable.joinProp
                } else {
                    val proxy = targetTable as TableProxy<*>
                    parent = proxy.__parent()
                    prop = proxy.__prop()
                }
                return if (parent != null && prop != null && implementor.prop.isId) {
                    Target(parent, prop, expr)
                } else {
                    Target(targetTable, implementor.prop, expr)
                }
            }
        }
    }

    private inner class UpdateSelectionExecutable<R>(
        private val selections: List<Selection<*>>,
        private val tupleCreator: TupleCreator<R>?,
        private val jdbcOptions: JdbcOptions
    ) : SelectionExecutable<R> {

        override fun execute(con: Connection?): List<R> =
            sqlClient.connectionManager.execute(con) { connection ->
                executeReturningImpl(connection, selections, tupleCreator, jdbcOptions)
            }

        override fun stream(con: Connection?): Stream<R> =
            streamReturningImpl(con, selections, tupleCreator, jdbcOptions)
    }

    private inner class UpdateReturningContextImpl(
        private val builder: SqlBuilder,
        private val ids: Collection<Any?>?,
        private val selections: List<Selection<*>>
    ) : Dialect.UpdateReturningContext {

        override fun sql(sql: String): Dialect.UpdateReturningContext {
            builder.sql(sql)
            return this
        }

        override fun appendUpdateStatement(): Dialect.UpdateReturningContext {
            renderTo(builder, ids)
            return this
        }

        override fun appendUpdateStatementWithReturning(): Dialect.UpdateReturningContext {
            renderTo(builder, ids, selections)
            return this
        }

        override fun appendReturningColumns(): Dialect.UpdateReturningContext {
            val astContext = builder.astContext
            astContext.pushStatement(updateQuery)
            try {
                renderReturningSelections(builder, selections, physicalUpdateType(), false)
            } finally {
                astContext.popStatement()
            }
            return this
        }
    }

    private inner class VisitorImpl(
        astContext: AstContext,
        private val dialect: Dialect?
    ) : TableUsageCollector(astContext) {

        private val joinedTypeStageTypes = LinkedHashSet<ImmutableType>()

        override fun visitTableReference(
            table: RealTable,
            prop: ImmutableProp?,
            rawId: Boolean
        ) {
            super.visitTableReference(table, prop, rawId)
            collectJoinedTypeStageRequirement(table, prop)
            if (dialect != null) {
                validateTable(table)
            }
        }

        fun joinedTypeStageTypes(): Collection<ImmutableType> = joinedTypeStageTypes

        private fun collectJoinedTypeStageRequirement(
            table: RealTable,
            prop: ImmutableProp?
        ) {
            val updateTable = tableLikeImplementor
            if (!updateTable.isJoinedTypeBranchRoot()) {
                return
            }
            val updateType = updateTable.immutableType
            val physicalType = physicalUpdateType()
            if (table.tableLikeImplementor === updateTable) {
                collectJoinedTypeStage(prop, updateType, physicalType)
                return
            }
            var current: RealTable = table
            while (true) {
                val parent = current.parent ?: break
                if (parent.tableLikeImplementor === updateTable &&
                    current.tableLikeImplementor is TableImplementor<*>
                ) {
                    val joinProp =
                        (current.tableLikeImplementor as TableImplementor<*>).joinProp
                    collectJoinedTypeStage(joinProp, updateType, physicalType)
                    return
                }
                current = parent
            }
        }

        private fun collectJoinedTypeStage(
            prop: ImmutableProp?,
            updateType: ImmutableType,
            physicalType: ImmutableType
        ) {
            if (prop == null || prop.isId || prop.toOriginal().isId) {
                return
            }
            val stageType = updateType.inheritanceInfo!!
                .getTableTypeForProp(prop, updateType)
            if (stageType != null && stageType !== physicalType) {
                joinedTypeStageTypes.add(stageType)
            }
        }

        private fun validateTable(table: RealTable) {
            val dialect = this.dialect!!
            if (table.tableLikeImplementor.statement !== updateQuery) {
                return
            }
            if (getTableUsedState(table) == TableUsedState.USED) {
                if (table.parent != null && dialect.getUpdateJoin() == null) {
                    throw ExecutionException(
                        "Table joins for update statement is forbidden by the current dialect, " +
                            "but there is a join '" +
                            table.tableLikeImplementor +
                            "'."
                    )
                }
                if (table.parent != null &&
                    table.parent?.parent == null &&
                    dialect.getUpdateJoin() != null &&
                    dialect.getUpdateJoin()!!.getFrom() == UpdateJoin.From.AS_JOIN
                ) {
                    val reason = Lazy(Supplier {
                        "because current dialect '" +
                            dialect.javaClass.name +
                            "' " +
                            "indicates that the first level table joins in update statement " +
                            "must be rendered as 'from' clause, " +
                            "but there is a first level table join whose join type is outer: '" +
                            table.tableLikeImplementor +
                            "'."
                    })
                    val implementor = table.tableLikeImplementor
                    if (implementor is TableImplementor<*>) {
                        if (implementor.joinType != JoinType.INNER) {
                            throw ExecutionException(
                                "The first level table joins cannot be outer join " + reason.get()
                            )
                        }
                        if (implementor.weakJoinHandle != null) {
                            throw ExecutionException(
                                "The first level table joins cannot be weak join " + reason.get()
                            )
                        }
                    }
                }
            }
            if (table.parent != null) {
                validateTable(table.parent!!)
            }
        }
    }
}
