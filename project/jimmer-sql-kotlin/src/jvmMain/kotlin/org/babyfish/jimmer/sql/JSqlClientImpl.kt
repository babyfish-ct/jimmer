package org.babyfish.jimmer.sql

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.sql.association.meta.AssociationProp
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.impl.EntitiesImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableProxies
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbols
import org.babyfish.jimmer.sql.ast.impl.mutation.*
import org.babyfish.jimmer.sql.ast.impl.query.*
import org.babyfish.jimmer.sql.ast.impl.table.JWeakJoinLambdaFactory
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinLambda
import org.babyfish.jimmer.sql.ast.impl.util.JdbcOptionValidator
import org.babyfish.jimmer.sql.ast.mutation.MutableDelete
import org.babyfish.jimmer.sql.ast.mutation.MutableInsert
import org.babyfish.jimmer.sql.ast.mutation.MutableUpdate
import org.babyfish.jimmer.sql.ast.mutation.MutableUpsert
import org.babyfish.jimmer.sql.ast.query.MutableBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRecursiveBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.table.*
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.cache.*
import org.babyfish.jimmer.sql.di.*
import org.babyfish.jimmer.sql.dialect.DefaultDialect
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.event.binlog.BinLogPropReader
import org.babyfish.jimmer.sql.event.binlog.impl.BinLogImpl
import org.babyfish.jimmer.sql.event.binlog.impl.BinLogParser
import org.babyfish.jimmer.sql.event.impl.TriggersImpl
import org.babyfish.jimmer.sql.exception.DatabaseValidationException
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.FilterConfig
import org.babyfish.jimmer.sql.filter.Filters
import org.babyfish.jimmer.sql.filter.impl.FilterManager
import org.babyfish.jimmer.sql.filter.impl.LogicalDeletedFilterProvider
import org.babyfish.jimmer.sql.loader.graphql.Loaders
import org.babyfish.jimmer.sql.loader.graphql.impl.LoadersImpl
import org.babyfish.jimmer.sql.meta.*
import org.babyfish.jimmer.sql.runtime.*
import org.babyfish.jimmer.sql.transaction.Propagation
import org.babyfish.jimmer.sql.transaction.TxConnectionManager
import org.slf4j.LoggerFactory
import java.lang.reflect.Type
import java.math.BigDecimal
import java.math.BigInteger
import java.sql.SQLException
import java.time.ZoneId
import java.util.*
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier

class JSqlClientImpl private constructor(
    connectionManager: ConnectionManager?,
    slaveConnectionManager: ConnectionManager?,
    dialect: Dialect,
    executor: Executor?,
    executorContextPrefixes: List<String>?,
    sqlFormatter: SqlFormatter,
    jsonCodec: JsonCodec,
    defaultReferenceFetchType: ReferenceFetchType,
    maxJoinFetchDepth: Int,
    zoneId: ZoneId?,
    generatorManager: GeneratorManager,
    scalarProviderManager: ScalarProviderManager,
    defaultBatchSize: Int,
    defaultListBatchSize: Int,
    defaultJdbcFetchSize: Int?,
    defaultJdbcQueryTimeout: Int?,
    inListPaddingEnabled: Boolean,
    expandedInListPaddingEnabled: Boolean,
    offsetOptimizingThreshold: Int,
    reverseSortOptimizationEnabled: Boolean,
    maxCommandJoinCount: Int,
    mutationTransactionRequired: Boolean,
    targetTransferable: Boolean,
    defaultTypeChangeAllowed: Boolean,
    defaultSaveReturningEnabled: Boolean,
    defaultSaveResultReadsAllProperties: Boolean,
    explicitBatchEnabled: Boolean,
    dumbBatchAcceptable: Boolean,
    constraintViolationTranslatable: Boolean,
    exceptionTranslator: ExceptionTranslator<Exception>?,
    entities: EntitiesImpl?,
    entityManager: EntityManager,
    caches: Caches,
    triggers: TriggersImpl,
    transactionTriggers: TriggersImpl?,
    metadataStrategy: MetadataStrategy,
    binLog: BinLog?,
    filterManager: FilterManager,
    dissociationLogicalDeleteEnabled: Boolean,
    transientResolverManager: TransientResolverManager,
    defaultDissociationActionCheckable: Boolean,
    idOnlyTargetCheckingLevel: IdOnlyTargetCheckingLevel,
    draftPreProcessorManager: DraftPreProcessorManager,
    draftInterceptorManager: DraftInterceptorManager,
    microServiceName: String,
    microServiceExchange: MicroServiceExchange?
) : JSqlClientImplementor {

    override val connectionManager: ConnectionManager =
        connectionManager ?: ConnectionManager.EXTERNAL_ONLY

    private val _slaveConnectionManager: ConnectionManager? = slaveConnectionManager

    override val dialect: Dialect = dialect

    override val executor: Executor = executor ?: DefaultExecutor.INSTANCE

    override val executorContextPrefixes: List<String>? =
        executorContextPrefixes?.let { Collections.unmodifiableList(it) }

    override val sqlFormatter: SqlFormatter = sqlFormatter

    override val jsonCodec: JsonCodec = jsonCodec

    private val defaultValueCache: PropCache<Ref<Any>?> =
        PropCache({ resolveDefaultValue(it) }, true)

    override val defaultReferenceFetchType: ReferenceFetchType = defaultReferenceFetchType

    override val maxJoinFetchDepth: Int = maxJoinFetchDepth

    override val zoneId: ZoneId = zoneId ?: ZoneId.systemDefault()

    private val _generatorManager: GeneratorManager = generatorManager

    private val _scalarProviderManager: ScalarProviderManager = scalarProviderManager

    override val defaultBatchSize: Int = defaultBatchSize

    override val defaultListBatchSize: Int = defaultListBatchSize

    override val defaultJdbcFetchSize: Int? = defaultJdbcFetchSize

    override val defaultJdbcQueryTimeout: Int? = defaultJdbcQueryTimeout

    override val isInListPaddingEnabled: Boolean = inListPaddingEnabled

    override val isExpandedInListPaddingEnabled: Boolean = expandedInListPaddingEnabled

    override val offsetOptimizingThreshold: Int = offsetOptimizingThreshold

    override val isReverseSortOptimizationEnabled: Boolean = reverseSortOptimizationEnabled

    override val maxCommandJoinCount: Int = maxCommandJoinCount

    override val isMutationTransactionRequired: Boolean = mutationTransactionRequired

    override val isTargetTransferable: Boolean = targetTransferable

    override val isDefaultTypeChangeAllowed: Boolean = defaultTypeChangeAllowed

    override val isDefaultSaveReturningEnabled: Boolean = defaultSaveReturningEnabled

    override val isDefaultSaveResultReadsAllProperties: Boolean = defaultSaveResultReadsAllProperties

    private val _explicitBatchEnabled: Boolean = explicitBatchEnabled

    private val _dumbBatchAcceptable: Boolean = dumbBatchAcceptable

    override val isConstraintViolationTranslatable: Boolean = constraintViolationTranslatable

    override val exceptionTranslator: ExceptionTranslator<Exception>? = exceptionTranslator

    private val _entities: EntitiesImpl =
        entities?.forSqlClient(this) ?: EntitiesImpl(this)

    override val entities: Entities
        get() = _entities

    override val entityManager: EntityManager = entityManager

    override val caches: Caches = caches

    private val _triggers: TriggersImpl = triggers

    override val triggers: Triggers
        get() = _triggers

    private val _transactionTriggers: TriggersImpl? = transactionTriggers

    override val metadataStrategy: MetadataStrategy = metadataStrategy

    private val _binLog: BinLog? = binLog

    override val filters: Filters
        get() = _filterManager

    private val _filterManager: FilterManager = filterManager

    override val isDissociationLogicalDeleteEnabled: Boolean = dissociationLogicalDeleteEnabled

    private val _transientResolverManager: TransientResolverManager = transientResolverManager

    override val isDefaultDissociationActionCheckable: Boolean = defaultDissociationActionCheckable

    override val idOnlyTargetCheckingLevel: IdOnlyTargetCheckingLevel = idOnlyTargetCheckingLevel

    private val _draftPreProcessorManager: DraftPreProcessorManager = draftPreProcessorManager

    private val _draftInterceptorManager: DraftInterceptorManager = draftInterceptorManager

    override val microServiceName: String = microServiceName

    override val microServiceExchange: MicroServiceExchange? =
        microServiceExchange?.withJsonCodec(jsonCodec)

    override val loaders: Loaders = LoadersImpl(this)

    private val readerManager: ReaderManager = ReaderManager(this)

    private val uniqueConstraintCache: ClassCache<Boolean> =
        ClassCache({ createUniqueConstraintUsed(it) })

    override fun getSlaveConnectionManager(forUpdate: Boolean): ConnectionManager {
        val slave = _slaveConnectionManager
        if (slave != null && !forUpdate) {
            return slave
        }
        return connectionManager
    }

    override val generatorContext: GeneratorContext
        get() = _generatorManager

    override fun getDefaultValueRef(prop: ImmutableProp): Ref<Any>? =
        if (prop.hasDefaultValue()) defaultValueCache.get(prop) else null

    private fun resolveDefaultValue(prop: ImmutableProp): Ref<Any>? {
        val codec = if (prop.getAnnotation(Serialized::class.java) != null ||
            prop.returnClass.isAnnotationPresent(Serialized::class.java)
        ) {
            _scalarProviderManager.serializedJsonCodec(prop)
        } else {
            jsonCodec
        }
        return prop.getDefaultValueRef(codec)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T, S> getScalarProvider(scalarType: Class<T>): ScalarProvider<T, S>? =
        _scalarProviderManager.getProvider(scalarType) as ScalarProvider<T, S>?

    @Suppress("UNCHECKED_CAST")
    override fun <T, S> getScalarProvider(prop: TypedProp<T, *>): ScalarProvider<T, S>? =
        _scalarProviderManager.getProvider(prop.unwrap()) as ScalarProvider<T, S>?

    @Suppress("UNCHECKED_CAST")
    override fun <T, S> getScalarProvider(prop: ImmutableProp): ScalarProvider<T, S>? =
        _scalarProviderManager.getProvider(prop) as ScalarProvider<T, S>?

    override fun isBatchForbidden(dumbBatchAcceptable: Boolean): Boolean {
        if (!_explicitBatchEnabled && dialect.isExplicitBatchRequired()) {
            return true
        }
        if (!dialect.isBatchDumb()) {
            return false
        }
        return !dumbBatchAcceptable && !_dumbBatchAcceptable
    }

    override fun isUpsertWithUniqueConstraintSupported(type: ImmutableType): Boolean =
        uniqueConstraintCache.get(type.javaClass)

    override fun <T : TableProxy<*>> createQuery(table: T): MutableRootQuery<T> {
        if (table is TableEx<*> && table.__baseTableOwner() == null) {
            throw IllegalArgumentException("Top-level query does not support TableEx")
        }
        return MutableRootQueryImpl(this, table, ExecutionPurpose.QUERY, FilterLevel.DEFAULT)
    }

    override fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>> createQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableRootQuery<AssociationTable<SE, ST, TE, TT>> {
        if (table !is TableProxy<*>) {
            throw IllegalArgumentException("The argument \"table\" must be proxy")
        }
        return MutableRootQueryImpl(this, table, ExecutionPurpose.QUERY, FilterLevel.DEFAULT)
    }

    override fun <T : BaseTable> createQuery(baseTable: T): MutableRootQuery<T> =
        MutableRootQueryImpl(this, baseTable, ExecutionPurpose.QUERY, FilterLevel.DEFAULT)

    override fun createBaseQuery(): MutableBaseQuery =
        MutableBaseQueryImpl(this)

    override fun createBaseQuery(table: TableProxy<*>): MutableBaseQuery =
        MutableBaseQueryImpl(this, table)

    override fun createBaseQuery(table: AssociationTable<*, *, *, *>): MutableBaseQuery {
        if (table !is TableProxy<*>) {
            throw IllegalArgumentException("The association table must be a table proxy")
        }
        return MutableBaseQueryImpl(this, table)
    }

    override fun createBaseQuery(table: BaseTable): MutableBaseQuery =
        MutableBaseQueryImpl(this, table)

    @Suppress("UNCHECKED_CAST")
    override fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinLambda: WeakJoin<T, R>
    ): MutableRecursiveBaseQuery<R> {
        val lambda = JWeakJoinLambdaFactory.get(weakJoinLambda)
        val handle = WeakJoinHandle.of(
            lambda,
            true,
            true,
            weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
        )
        val recursiveTable = BaseTableProxies.wrap<R>(
            BaseTableSymbols.of(recursiveRef, table, handle, JoinType.INNER)
        )
        return MutableRecursiveBaseQueryImpl(this, table, recursiveTable)
    }

    override fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinType: Class<out WeakJoin<T, R>>
    ): MutableRecursiveBaseQuery<R> {
        val handle = WeakJoinHandle.of(weakJoinType)
        val recursiveTable = BaseTableProxies.wrap<R>(
            BaseTableSymbols.of(recursiveRef, table, handle, JoinType.INNER)
        )
        return MutableRecursiveBaseQueryImpl(this, table, recursiveTable)
    }

    override fun createUpdate(table: TableProxy<*>): MutableUpdate =
        MutableUpdateImpl(this, table)

    override fun createDelete(table: TableProxy<*>): MutableDelete =
        MutableDeleteImpl(this, table)

    override fun <S : TableLike<*>> createInsert(target: TableProxy<*>, source: S): MutableInsert<S> =
        MutableInsertImpl(this, target, source)

    override fun <S : TableLike<*>> createInsert(
        target: AssociationTable<*, *, *, *>,
        source: S
    ): MutableInsert<S> {
        if (target !is TableProxy<*>) {
            throw IllegalArgumentException("The association target must be a table proxy")
        }
        return MutableInsertImpl(this, target, source)
    }

    override fun <S : TableLike<*>> createUpsert(target: TableProxy<*>, source: S): MutableUpsert<S> =
        MutableUpsertImpl(this, target, source)

    override fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
        MutableSubQueryImpl(this, table)

    override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery {
        if (table !is TableProxy<*>) {
            throw IllegalArgumentException("The argument \"table\" must be proxy")
        }
        return MutableSubQueryImpl(this, table)
    }

    override fun <R> transaction(propagation: Propagation, block: Supplier<R>): R {
        val cm = connectionManager
        if (cm !is TxConnectionManager) {
            throw IllegalStateException(
                "The current connection manager is not \"" +
                    TxConnectionManager::class.java.name +
                    "\""
            )
        }
        return cm.executeTransaction(propagation, Function { con -> block.get() })
    }

    override fun validateDatabase(): DatabaseValidationException? {
        val cm: ConnectionManager? = connectionManager
        if (cm == null) {
            throw IllegalStateException(
                "The `connectionManager` of must be configured when `validate` is configured"
            )
        }
        return cm.execute(Function { con ->
            try {
                DatabaseValidators.validate(
                    entityManager,
                    microServiceName,
                    isDefaultDissociationActionCheckable,
                    metadataStrategy,
                    null,
                    con
                )
            } catch (ex: SQLException) {
                throw ExecutionException(
                    "Cannot validate the database because of SQL exception",
                    ex
                )
            }
        })
    }

    override val cacheOperator: CacheOperator
        get() = (caches as CachesImpl).getOperator()!!

    override val triggerType: TriggerType
        get() = when {
            _transactionTriggers == null -> TriggerType.BINLOG_ONLY
            _transactionTriggers === _triggers -> TriggerType.TRANSACTION_ONLY
            else -> TriggerType.BOTH
        }

    override fun getTriggers(transaction: Boolean): Triggers {
        if (transaction) {
            return _transactionTriggers
                ?: throw IllegalStateException("Transaction triggers is not supported by current sql client")
        }
        return _triggers
    }

    override val binLog: BinLog
        get() = _binLog
            ?: throw IllegalStateException("binLog is not supported because the entityManager of sql client is not specified")

    override fun getAssociations(prop: TypedProp.Association<*, *>): Associations =
        getAssociations(prop.unwrap())

    override fun getAssociations(immutableProp: ImmutableProp): Associations =
        getAssociations(AssociationType.of(immutableProp))

    override fun getAssociations(associationType: AssociationType): Associations =
        AssociationsImpl(this, null, associationType)

    override fun caches(block: Consumer<CacheDisableConfig>): JSqlClientImplementor {
        val cfg = CacheDisableConfig()
        block.accept(cfg)
        return JSqlClientImpl(
            connectionManager,
            _slaveConnectionManager,
            dialect,
            executor,
            executorContextPrefixes,
            sqlFormatter,
            jsonCodec,
            defaultReferenceFetchType,
            maxJoinFetchDepth,
            zoneId,
            _generatorManager,
            _scalarProviderManager,
            defaultBatchSize,
            defaultListBatchSize,
            defaultJdbcFetchSize,
            defaultJdbcQueryTimeout,
            isInListPaddingEnabled,
            isExpandedInListPaddingEnabled,
            offsetOptimizingThreshold,
            isReverseSortOptimizationEnabled,
            maxCommandJoinCount,
            isMutationTransactionRequired,
            isTargetTransferable,
            isDefaultTypeChangeAllowed,
            isDefaultSaveReturningEnabled,
            isDefaultSaveResultReadsAllProperties,
            _explicitBatchEnabled,
            _dumbBatchAcceptable,
            isConstraintViolationTranslatable,
            exceptionTranslator,
            _entities,
            entityManager,
            CachesImpl(caches as CachesImpl, cfg),
            _triggers,
            _transactionTriggers,
            metadataStrategy,
            _binLog,
            _filterManager,
            isDissociationLogicalDeleteEnabled,
            _transientResolverManager,
            isDefaultDissociationActionCheckable,
            idOnlyTargetCheckingLevel,
            _draftPreProcessorManager,
            _draftInterceptorManager,
            microServiceName,
            microServiceExchange
        )
    }

    override fun filters(block: Consumer<FilterConfig>): JSqlClientImplementor {
        val cfg = FilterConfig(_filterManager)
        block.accept(cfg)
        if (cfg.filterManager === _filterManager) {
            return this
        }
        return JSqlClientImpl(
            connectionManager,
            _slaveConnectionManager,
            dialect,
            executor,
            executorContextPrefixes,
            sqlFormatter,
            jsonCodec,
            defaultReferenceFetchType,
            maxJoinFetchDepth,
            zoneId,
            _generatorManager,
            _scalarProviderManager,
            defaultBatchSize,
            defaultListBatchSize,
            defaultJdbcFetchSize,
            defaultJdbcQueryTimeout,
            isInListPaddingEnabled,
            isExpandedInListPaddingEnabled,
            offsetOptimizingThreshold,
            isReverseSortOptimizationEnabled,
            maxCommandJoinCount,
            isMutationTransactionRequired,
            isTargetTransferable,
            isDefaultTypeChangeAllowed,
            isDefaultSaveReturningEnabled,
            isDefaultSaveResultReadsAllProperties,
            _explicitBatchEnabled,
            _dumbBatchAcceptable,
            isConstraintViolationTranslatable,
            exceptionTranslator,
            _entities,
            entityManager,
            caches,
            _triggers,
            _transactionTriggers,
            metadataStrategy,
            _binLog,
            cfg.filterManager,
            isDissociationLogicalDeleteEnabled,
            _transientResolverManager,
            isDefaultDissociationActionCheckable,
            idOnlyTargetCheckingLevel,
            _draftPreProcessorManager,
            _draftInterceptorManager,
            microServiceName,
            microServiceExchange
        )
    }

    override fun disableSlaveConnectionManager(): JSqlClientImplementor {
        if (_slaveConnectionManager == null) {
            return this
        }
        return JSqlClientImpl(
            connectionManager,
            null,
            dialect,
            executor,
            executorContextPrefixes,
            sqlFormatter,
            jsonCodec,
            defaultReferenceFetchType,
            maxJoinFetchDepth,
            zoneId,
            _generatorManager,
            _scalarProviderManager,
            defaultBatchSize,
            defaultListBatchSize,
            defaultJdbcFetchSize,
            defaultJdbcQueryTimeout,
            isInListPaddingEnabled,
            isExpandedInListPaddingEnabled,
            offsetOptimizingThreshold,
            isReverseSortOptimizationEnabled,
            maxCommandJoinCount,
            isMutationTransactionRequired,
            isTargetTransferable,
            isDefaultTypeChangeAllowed,
            isDefaultSaveReturningEnabled,
            isDefaultSaveResultReadsAllProperties,
            _explicitBatchEnabled,
            _dumbBatchAcceptable,
            isConstraintViolationTranslatable,
            exceptionTranslator,
            _entities,
            entityManager,
            caches,
            _triggers,
            _transactionTriggers,
            metadataStrategy,
            _binLog,
            _filterManager,
            isDissociationLogicalDeleteEnabled,
            _transientResolverManager,
            isDefaultDissociationActionCheckable,
            idOnlyTargetCheckingLevel,
            _draftPreProcessorManager,
            _draftInterceptorManager,
            microServiceName,
            microServiceExchange
        )
    }

    override fun executor(executor: Executor?): JSqlClientImplementor {
        val resolved = executor ?: DefaultExecutor.INSTANCE
        if (this.executor == resolved) {
            return this
        }
        return JSqlClientImpl(
            connectionManager,
            _slaveConnectionManager,
            dialect,
            resolved,
            executorContextPrefixes,
            sqlFormatter,
            jsonCodec,
            defaultReferenceFetchType,
            maxJoinFetchDepth,
            zoneId,
            _generatorManager,
            _scalarProviderManager,
            defaultBatchSize,
            defaultListBatchSize,
            defaultJdbcFetchSize,
            defaultJdbcQueryTimeout,
            isInListPaddingEnabled,
            isExpandedInListPaddingEnabled,
            offsetOptimizingThreshold,
            isReverseSortOptimizationEnabled,
            maxCommandJoinCount,
            isMutationTransactionRequired,
            isTargetTransferable,
            isDefaultTypeChangeAllowed,
            isDefaultSaveReturningEnabled,
            isDefaultSaveResultReadsAllProperties,
            _explicitBatchEnabled,
            _dumbBatchAcceptable,
            isConstraintViolationTranslatable,
            exceptionTranslator,
            _entities,
            entityManager,
            caches,
            _triggers,
            _transactionTriggers,
            metadataStrategy,
            _binLog,
            _filterManager,
            isDissociationLogicalDeleteEnabled,
            _transientResolverManager,
            isDefaultDissociationActionCheckable,
            idOnlyTargetCheckingLevel,
            _draftPreProcessorManager,
            _draftInterceptorManager,
            microServiceName,
            microServiceExchange
        )
    }

    override fun getResolver(prop: ImmutableProp): TransientResolver<*, *>? =
        _transientResolverManager.get(prop)

    override val transientResolverProvider: StrategyProvider<TransientResolver<*, *>>
        get() = _transientResolverManager.getTransientResolverProvider()

    override fun getDraftPreProcessor(type: ImmutableType): DraftPreProcessor<*>? =
        _draftPreProcessorManager.get(type)

    override fun getDraftInterceptor(type: ImmutableType): DraftInterceptor<*, *>? =
        _draftInterceptorManager.get(type)

    override fun getReader(type: Class<*>): Reader<*>? =
        readerManager.reader(type)

    override fun getViewReader(metadata: DtoMetadata<*, *>): Reader<*>? =
        readerManager.viewReader(metadata)

    override fun getReader(type: ImmutableType): Reader<*>? =
        readerManager.reader(type)

    override fun getReader(prop: ImmutableProp): Reader<*>? =
        readerManager.reader(prop)

    private fun createUniqueConstraintUsed(type: Class<*>): Boolean {
        val keyUniqueConstraint = type.getAnnotation(KeyUniqueConstraint::class.java) ?: return false
        val immutableType = ImmutableType.get(type)
        val keyGroupMap = immutableType.keyMatcher.toMap()
        if (keyGroupMap.isEmpty()) {
            throw ModelException(
                "Illegal type \"" +
                    immutableType +
                    "\", it cannot be decorated by \"@" +
                    KeyUniqueConstraint::class.java.name +
                    "\" because it have no property decorated by \"@" +
                    Key::class.java.name +
                    "\""
            )
        }
        if (keyUniqueConstraint.noMoreUniqueConstraints && keyGroupMap.size > 1) {
            throw ModelException(
                "Illegal type \"" +
                    immutableType +
                    "\", the argument `noMoreUniqueConstraints` of \"@" +
                    KeyUniqueConstraint::class.java.name +
                    "\" cannot be true because its properties belong to several key groups " +
                    keyGroupMap.keys
            )
        }
        return dialect.isUpsertWithMultipleUniqueConstraintSupported() ||
            keyUniqueConstraint.noMoreUniqueConstraints
    }

    class BuilderImpl : JSqlClientImplementor.Builder {

        private var _connectionManager: ConnectionManager? = null

        private var _slaveConnectionManager: ConnectionManager? = null

        private var _dialect: Dialect = DefaultDialect.INSTANCE

        private var _executor: Executor? = null

        private var _executorContextPrefixes: List<String>? = null

        private var _sqlFormatter: SqlFormatter = SqlFormatter.SIMPLE

        private var _defaultReferenceFetchType: ReferenceFetchType = ReferenceFetchType.SELECT

        private var _maxJoinFetchDepth: Int = 3

        private var _zoneId: ZoneId? = null

        private var _userIdGeneratorProvider: UserIdGeneratorProvider? = null

        private var _dissociationLogicalDeleteEnabled: Boolean = false

        private var _logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider? = null

        private var _transientResolverProvider: TransientResolverProvider? = null

        private val typeScalarProviderMap: HashMap<Class<*>, ScalarProvider<*, *>> = HashMap()

        private val propScalarProviderMap: HashMap<ImmutableProp, ScalarProvider<*, *>> = HashMap()

        private var _propScalarProviderFactory: PropScalarProviderFactory? = null

        private var _jsonCodec: JsonCodec? = null

        private var _serializedJsonCodec: JsonCodec? = null

        private val serializedTypeJsonCodecMap: HashMap<Class<*>, JsonCodec> = HashMap()

        private val serializedPropJsonCodecMap: HashMap<ImmutableProp, JsonCodec> = HashMap()

        private var _defaultJsonProviderCreator: Function<ImmutableProp?, ScalarProvider<*, *>?>? = null

        private val idGeneratorMap: HashMap<Class<*>?, IdGenerator?> = HashMap()

        private var _defaultEnumStrategy: EnumType.Strategy = EnumType.Strategy.NAME

        private var _databaseSchemaStrategy: DatabaseSchemaStrategy = DatabaseSchemaStrategy.IMPLICIT

        private var _databaseNamingStrategy: DatabaseNamingStrategy = DefaultDatabaseNamingStrategy.UPPER_CASE

        private var _metaStringResolver: MetaStringResolver = MetaStringResolver.NO_OP

        private var _defaultBatchSize: Int = JSqlClient.Builder.DEFAULT_BATCH_SIZE

        private var _defaultListBatchSize: Int = JSqlClient.Builder.DEFAULT_LIST_BATCH_SIZE

        private var _defaultJdbcFetchSize: Int? = null

        private var _defaultJdbcQueryTimeout: Int? = null

        private var _inListPaddingEnabled: Boolean = false

        private var _expandedInListPaddingEnabled: Boolean = false

        private var _offsetOptimizingThreshold: Int = Int.MAX_VALUE

        private var _reverseSortOptimizationEnabled: Boolean = false

        private var _maxCommandJoinCount: Int = 2

        private var _mutationTransactionRequired: Boolean = false

        private var _userEntityManager: EntityManager? = null

        private var _defaultEntityManager: EntityManager? = null

        private val cacheConfig: CacheConfig = CacheConfig()

        private var _triggerType: TriggerType = TriggerType.BINLOG_ONLY

        private var _triggers: TriggersImpl? = null

        private var _transactionTriggers: TriggersImpl? = null

        private var _logicalDeletedBehavior: LogicalDeletedBehavior = LogicalDeletedBehavior.DEFAULT

        private val filters: MutableList<Filter<*>> = ArrayList()

        private val disabledFilters: MutableSet<Filter<*>> = HashSet()

        private var _defaultDissociationActionCheckable: Boolean = true

        private var _idOnlyTargetCheckingLevel: IdOnlyTargetCheckingLevel = IdOnlyTargetCheckingLevel.NONE

        private val processors: MutableCollection<DraftPreProcessor<*>> = ArrayList()

        private val interceptors: MutableList<DraftInterceptor<*, *>> = ArrayList()

        private var _binLogJsonCodec: JsonCodec? = null

        private val binLogPropReaderMap: HashMap<ImmutableProp, BinLogPropReader> = HashMap()

        private val typeBinLogPropReaderMap: HashMap<Class<*>, BinLogPropReader> = HashMap()

        private var _isForeignKeyEnabledByDefault: Boolean = true

        private var _targetTransferable: Boolean = false

        private var _defaultTypeChangeAllowed: Boolean = false

        private var _defaultSaveReturningEnabled: Boolean = true

        private var _defaultSaveResultReadsAllProperties: Boolean = false

        private var _explicitBatchEnabled: Boolean = false

        private var _dumbBatchAcceptable: Boolean = false

        private var _constraintViolationTranslatable: Boolean = true

        private val exceptionTranslators: MutableSet<ExceptionTranslator<*>> = LinkedHashSet()

        private val customizers: MutableSet<Customizer> = LinkedHashSet()

        private val initializers: MutableSet<Initializer> = LinkedHashSet()

        private var _databaseValidationMode: DatabaseValidationMode = DatabaseValidationMode.NONE

        private var _aopProxyProvider: AopProxyProvider? = null

        private var _microServiceName: String = ""

        private var _microServiceExchange: MicroServiceExchange? = null

        override val connectionManager: ConnectionManager?
            get() = _connectionManager

        override val dialect: Dialect
            get() = _dialect

        override fun setConnectionManager(connectionManager: ConnectionManager?): JSqlClient.Builder {
            _connectionManager = connectionManager
            return this
        }

        override fun setSlaveConnectionManager(connectionManager: ConnectionManager?): JSqlClient.Builder {
            _slaveConnectionManager = connectionManager
            return this
        }

        override fun setDialect(dialect: Dialect?): JSqlClient.Builder {
            _dialect = dialect ?: DefaultDialect.INSTANCE
            return this
        }

        override fun setExecutor(executor: Executor?): JSqlClient.Builder {
            _executor = executor
            return this
        }

        override fun setExecutorContextPrefixes(
            prefixes: Collection<@JvmSuppressWildcards String?>?
        ): JSqlClient.Builder {
            if (prefixes == null || prefixes.isEmpty()) {
                _executorContextPrefixes = null
            } else {
                val set = TreeSet<String>()
                for (prefix in prefixes) {
                    if (prefix != null && prefix.isNotEmpty()) {
                        set.add(prefix)
                    }
                }
                _executorContextPrefixes = if (set.isEmpty()) null else ArrayList(set)
            }
            return this
        }

        override fun setSqlFormatter(formatter: SqlFormatter?): JSqlClient.Builder {
            _sqlFormatter = formatter ?: SqlFormatter.SIMPLE
            return this
        }

        override fun setDefaultReferenceFetchType(
            defaultReferenceFetchType: ReferenceFetchType?
        ): JSqlClient.Builder {
            if (defaultReferenceFetchType == null || defaultReferenceFetchType == ReferenceFetchType.AUTO) {
                throw IllegalArgumentException("The default reference fetch type cannot be null or \"AUTO\"")
            }
            _defaultReferenceFetchType = defaultReferenceFetchType
            return this
        }

        override fun setMaxJoinFetchDepth(maxJoinFetchDepth: Int): JSqlClient.Builder {
            _maxJoinFetchDepth = maxJoinFetchDepth
            return this
        }

        override fun setZoneId(zoneId: ZoneId?): JSqlClient.Builder {
            _zoneId = zoneId
            return this
        }

        override fun setUserIdGeneratorProvider(
            userIdGeneratorProvider: UserIdGeneratorProvider?
        ): JSqlClient.Builder {
            _userIdGeneratorProvider = userIdGeneratorProvider
            return this
        }

        override fun setDissociationLogicalDeleteEnabled(enabled: Boolean): JSqlClient.Builder {
            _dissociationLogicalDeleteEnabled = enabled
            return this
        }

        override fun setLogicalDeletedValueGeneratorProvider(
            logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider?
        ): JSqlClient.Builder {
            _logicalDeletedValueGeneratorProvider = logicalDeletedValueGeneratorProvider
            return this
        }

        override fun setTransientResolverProvider(
            transientResolverProvider: TransientResolverProvider?
        ): JSqlClient.Builder {
            _transientResolverProvider = transientResolverProvider
            return this
        }

        override fun setIdGenerator(idGenerator: IdGenerator?): JSqlClient.Builder =
            setIdGenerator(null, idGenerator)

        override fun setIdGenerator(
            entityType: Class<*>?,
            idGenerator: IdGenerator?
        ): JSqlClient.Builder {
            idGeneratorMap[entityType] = idGenerator
            return this
        }

        override fun addScalarProvider(scalarProvider: ScalarProvider<*, *>): JSqlClient.Builder {
            val props = scalarProvider.getHandledProps()
            if (props == null || props.isEmpty()) {
                addScalarProviderImpl(null, scalarProvider)
            } else {
                for (prop in props) {
                    if (prop == null) {
                        throw IllegalStateException(
                            "Each property of returned list of \"" +
                                scalarProvider.javaClass.name +
                                ".getHandledProps" +
                                "\" cannot be null"
                        )
                    }
                    if (!prop.isScalar(TargetLevel.ENTITY) && !prop.isScalarList) {
                        throw IllegalStateException(
                            "Each property of returned list of \"" +
                                scalarProvider.javaClass.name +
                                ".getHandledProps" +
                                "\" must be scalar, but \"" +
                                prop +
                                "\" is not"
                        )
                    }
                    addScalarProviderImpl(prop, scalarProvider)
                }
            }
            return this
        }

        override fun setScalarProvider(
            prop: TypedProp<*, *>?,
            scalarProvider: ScalarProvider<*, *>?
        ): JSqlClient.Builder {
            if (prop == null) {
                throw IllegalArgumentException("prop cannot be null")
            }
            addScalarProviderImpl(prop.unwrap(), scalarProvider!!)
            return this
        }

        override fun setScalarProvider(
            prop: ImmutableProp?,
            scalarProvider: ScalarProvider<*, *>?
        ): JSqlClient.Builder {
            if (prop == null) {
                throw IllegalArgumentException("prop cannot be null")
            }
            addScalarProviderImpl(prop, scalarProvider!!)
            return this
        }

        private fun addScalarProviderImpl(
            prop: ImmutableProp?,
            scalarProvider: ScalarProvider<*, *>
        ) {
            val scalarType = scalarProvider.scalarType
            if (prop == null) {
                if (scalarType !is Class<*>) {
                    throw IllegalStateException(
                        "Illegal scalar provider type \"" +
                            scalarProvider.javaClass.name +
                            "\" its scalar type argument cannot be \"" +
                            scalarType +
                            "\" because it is global scalar provider, " +
                            "please use property-specific scalar provider"
                    )
                }
                if (Classes.primitiveTypeOf(scalarType).isPrimitive ||
                    scalarType == String::class.java ||
                    scalarType == BigInteger::class.java ||
                    scalarType == BigDecimal::class.java
                ) {
                    throw IllegalStateException(
                        "Illegal global type scalar provider type \"" +
                            scalarProvider.javaClass.name +
                            "\" its scalar type argument cannot be \"" +
                            scalarType +
                            "\" because it is " +
                            (if (scalarType == String::class.java) "string" else "numeric") +
                            ". Please " +
                            "use non-standard type or " +
                            "use property level scalar provider"
                    )
                }
                if (typeScalarProviderMap.containsKey(scalarType)) {
                    throw IllegalStateException(
                        "Cannot set scalar provider for scalar type \"" +
                            scalarType +
                            "\" twice"
                    )
                }
                if (scalarType.isArray ||
                    Iterable::class.java.isAssignableFrom(scalarType) ||
                    Map::class.java.isAssignableFrom(scalarType)
                ) {
                    throw IllegalStateException(
                        "Illegal scalar provider type \"" +
                            scalarProvider.javaClass.name +
                            "\" its scalar type argument cannot be array, collection or map," +
                            " because it is global scalar provider, " +
                            "please use property-specific scalar provider"
                    )
                }
                typeScalarProviderMap[scalarType] = scalarProvider
            } else {
                if (!prop.isScalar(TargetLevel.ENTITY) && !prop.isScalarList) {
                    throw IllegalStateException(
                        "Cannot set scalar provider for property type \"" +
                            prop +
                            "\" because the property is not scalar property"
                    )
                }
                if (propScalarProviderMap.containsKey(prop)) {
                    throw IllegalStateException(
                        "Cannot set scalar provider for property type \"" +
                            prop +
                            "\" twice"
                    )
                }
                val originalProp = prop.toOriginal()
                if (originalProp !== prop) {
                    throw IllegalArgumentException(
                        "\"" +
                            prop +
                            "\" hides \"" +
                            originalProp +
                            "\", please add scalar provider for that hidden property"
                    )
                }
                propScalarProviderMap[prop] = scalarProvider
            }
        }

        override fun addPropScalarProviderFactory(
            factory: PropScalarProviderFactory?
        ): JSqlClient.Builder {
            _propScalarProviderFactory = PropScalarProviderFactory
                .combine(_propScalarProviderFactory, factory)
            return this
        }

        override fun setJsonCodec(jsonCodec: JsonCodec?): JSqlClient.Builder {
            _jsonCodec = jsonCodec
            return this
        }

        override fun setDefaultSerializedTypeJsonCodec(jsonCodec: JsonCodec?): JSqlClient.Builder {
            _serializedJsonCodec = jsonCodec
            return this
        }

        override fun setSerializedTypeJsonCodec(
            type: Class<*>?,
            jsonCodec: JsonCodec?
        ): JSqlClient.Builder {
            if (type == null || type == Any::class.java) {
                return setDefaultSerializedTypeJsonCodec(jsonCodec)
            }
            if (jsonCodec != null) {
                serializedTypeJsonCodecMap[type] = jsonCodec
            } else {
                serializedTypeJsonCodecMap.remove(type)
            }
            return this
        }

        override fun setSerializedPropJsonCodec(
            prop: TypedProp<*, *>?,
            jsonCodec: JsonCodec?
        ): JSqlClient.Builder =
            setSerializedPropJsonCodec(prop!!.unwrap(), jsonCodec)

        override fun setSerializedPropJsonCodec(
            prop: ImmutableProp?,
            jsonCodec: JsonCodec?
        ): JSqlClient.Builder {
            val propNotNull = prop!!
            if (propNotNull.getAnnotation(Serialized::class.java) == null) {
                throw IllegalArgumentException(
                    "Cannot set the serialized property json codec for \"" +
                        propNotNull +
                        "\" because it is not decorated by \"@" +
                        Serialized::class.java.name +
                        "\""
                )
            }
            if (jsonCodec != null) {
                serializedPropJsonCodecMap[propNotNull] = jsonCodec
            } else {
                serializedPropJsonCodecMap.remove(propNotNull)
            }
            return this
        }

        override fun setDefaultJsonProviderCreator(
            creator: Function<ImmutableProp?, ScalarProvider<*, *>?>?
        ): JSqlClient.Builder {
            _defaultJsonProviderCreator = creator
            return this
        }

        override fun setDefaultEnumStrategy(strategy: EnumType.Strategy?): JSqlClient.Builder {
            _defaultEnumStrategy = strategy ?: EnumType.Strategy.NAME
            return this
        }

        override fun setDatabaseSchemaStrategy(strategy: DatabaseSchemaStrategy?): JSqlClient.Builder {
            _databaseSchemaStrategy = strategy ?: DatabaseSchemaStrategy.IMPLICIT
            return this
        }

        override fun setDatabaseNamingStrategy(strategy: DatabaseNamingStrategy?): JSqlClient.Builder {
            _databaseNamingStrategy = strategy ?: DefaultDatabaseNamingStrategy.UPPER_CASE
            return this
        }

        override fun setMetaStringResolver(resolver: MetaStringResolver?): JSqlClient.Builder {
            _metaStringResolver = resolver ?: MetaStringResolver.NO_OP
            return this
        }

        override fun setDefaultBatchSize(size: Int): JSqlClient.Builder {
            if (size < 1) {
                throw IllegalStateException("size cannot be less than 1")
            }
            _defaultBatchSize = size
            return this
        }

        override fun setDefaultListBatchSize(size: Int): JSqlClient.Builder {
            if (size < 1) {
                throw IllegalStateException("size cannot be less than 1")
            }
            _defaultListBatchSize = size
            return this
        }

        override fun setDefaultJdbcFetchSize(fetchSize: Int?): JSqlClient.Builder {
            JdbcOptionValidator.validateDefaultFetchSize(fetchSize)
            _defaultJdbcFetchSize = fetchSize
            return this
        }

        override fun setDefaultJdbcQueryTimeout(queryTimeout: Int?): JSqlClient.Builder {
            JdbcOptionValidator.validateDefaultQueryTimeout(queryTimeout)
            _defaultJdbcQueryTimeout = queryTimeout
            return this
        }

        override fun setInListPaddingEnabled(enabled: Boolean): JSqlClient.Builder {
            _inListPaddingEnabled = enabled
            return this
        }

        override fun setExpandedInListPaddingEnabled(enabled: Boolean): JSqlClient.Builder {
            _expandedInListPaddingEnabled = enabled
            return this
        }

        override fun setOffsetOptimizingThreshold(threshold: Int): JSqlClient.Builder {
            if (threshold < 0) {
                throw IllegalArgumentException("`threshold` cannot be negative number")
            }
            _offsetOptimizingThreshold = threshold
            return this
        }

        override fun setReverseSortOptimizationEnabled(enabled: Boolean): JSqlClient.Builder {
            _reverseSortOptimizationEnabled = enabled
            return this
        }

        override fun setMaxCommandJoinCount(maxCommandJoinCount: Int): JSqlClient.Builder {
            if (maxCommandJoinCount < 0 || maxCommandJoinCount > 8) {
                throw IllegalArgumentException("maxCommandJoinCount must between 0 and 8")
            }
            _maxCommandJoinCount = maxCommandJoinCount
            return this
        }

        override fun setMutationTransactionRequired(required: Boolean): JSqlClient.Builder {
            _mutationTransactionRequired = required
            return this
        }

        override fun setEntityManager(entityManager: EntityManager?): JSqlClient.Builder {
            if (_userEntityManager != null && _userEntityManager !== entityManager) {
                throw IllegalStateException(
                    "The EntityManager of SqlBuilder.Builder can only be set once"
                )
            }
            _userEntityManager = entityManager
            return this
        }

        override fun setCaches(block: Consumer<CacheConfig>): JSqlClient.Builder {
            block.accept(cacheConfig)
            return this
        }

        override fun setCacheFactory(cacheFactory: CacheFactory?): JSqlClient.Builder {
            cacheConfig.setCacheFactory(cacheFactory)
            return this
        }

        override fun setCacheOperator(cacheOperator: CacheOperator?): JSqlClient.Builder {
            cacheConfig.setCacheOperator(cacheOperator)
            return this
        }

        override fun addCacheAbandonedCallback(callback: CacheAbandonedCallback?): JSqlClient.Builder {
            cacheConfig.addAbandonedCallback(callback)
            return this
        }

        override fun addCacheAbandonedCallbacks(
            callbacks: Collection<CacheAbandonedCallback?>
        ): JSqlClient.Builder {
            cacheConfig.addAbandonedCallbacks(callbacks)
            return this
        }

        override fun setTriggerType(triggerType: TriggerType?): JSqlClient.Builder {
            _triggerType = triggerType ?: TriggerType.BINLOG_ONLY
            return this
        }

        override fun setLogicalDeletedBehavior(behavior: LogicalDeletedBehavior?): JSqlClient.Builder {
            _logicalDeletedBehavior = behavior ?: LogicalDeletedBehavior.DEFAULT
            return this
        }

        override fun addFilters(vararg filters: Filter<*>): JSqlClient.Builder =
            addFilters(filters.asList())

        override fun addFilters(filters: Collection<Filter<*>?>): JSqlClient.Builder {
            for (filter in filters) {
                if (filter != null) {
                    if (filter is FilterManager.Exported) {
                        throw IllegalArgumentException("Cannot add filter which is exported by filter manager")
                    }
                    this.filters.add(filter)
                }
            }
            return this
        }

        override fun addDisabledFilters(vararg filters: Filter<*>): JSqlClient.Builder =
            addDisabledFilters(filters.asList())

        override fun addDisabledFilters(filters: Collection<Filter<*>?>): JSqlClient.Builder {
            for (filter in filters) {
                if (filter != null) {
                    this.filters.add(filter)
                    this.disabledFilters.add(filter)
                }
            }
            return this
        }

        override fun setDefaultDissociateActionCheckable(checkable: Boolean): JSqlClient.Builder {
            _defaultDissociationActionCheckable = checkable
            return this
        }

        override fun setIdOnlyTargetCheckingLevel(
            checkingLevel: IdOnlyTargetCheckingLevel?
        ): JSqlClient.Builder {
            _idOnlyTargetCheckingLevel = checkingLevel ?: IdOnlyTargetCheckingLevel.NONE
            return this
        }

        override fun addDraftPreProcessor(processor: DraftPreProcessor<*>?): JSqlClient.Builder =
            addDraftPreProcessors(Collections.singletonList(processor))

        override fun addDraftPreProcessors(vararg processors: DraftPreProcessor<*>): JSqlClient.Builder =
            addDraftPreProcessors(processors.asList())

        override fun addDraftPreProcessors(
            processors: Collection<@JvmSuppressWildcards DraftPreProcessor<*>?>
        ): JSqlClient.Builder {
            for (processor in processors) {
                if (processor != null) {
                    this.processors.add(processor)
                }
            }
            return this
        }

        override fun addDraftInterceptor(interceptor: DraftInterceptor<*, *>?): JSqlClient.Builder =
            addDraftInterceptors(Collections.singletonList(interceptor))

        override fun addDraftInterceptors(vararg interceptors: DraftInterceptor<*, *>): JSqlClient.Builder =
            addDraftInterceptors(interceptors.asList())

        override fun addDraftInterceptors(
            interceptors: Collection<DraftInterceptor<*, *>?>
        ): JSqlClient.Builder {
            for (interceptor in interceptors) {
                if (interceptor != null) {
                    this.interceptors.add(interceptor)
                }
            }
            return this
        }

        override fun setDefaultBinLogJsonCodec(jsonCodec: JsonCodec?): JSqlClient.Builder {
            _binLogJsonCodec = jsonCodec
            return this
        }

        override fun setBinLogPropReader(
            prop: ImmutableProp,
            reader: BinLogPropReader?
        ): JSqlClient.Builder {
            if (prop.isEmbedded(EmbeddedLevel.BOTH)) {
                throw IllegalArgumentException(
                    "Cannot set bin log reader for embedded property \"" +
                        prop +
                        "\""
                )
            }
            if (!prop.isScalar(TargetLevel.ENTITY)) {
                throw IllegalArgumentException(
                    "Cannot set bin log reader for non-scalar property \"" +
                        prop +
                        "\""
                )
            }
            if (!prop.isColumnDefinition) {
                throw IllegalArgumentException(
                    "Cannot set bin log reader for property \"" +
                        prop +
                        "\" which is not column definition"
                )
            }
            if (prop is AssociationProp) {
                throw IllegalArgumentException(
                    "Cannot set bin log reader for association property \"" +
                        prop +
                        "\""
                )
            }
            if (reader != null) {
                binLogPropReaderMap[prop] = reader
            } else {
                binLogPropReaderMap.remove(prop)
            }
            return this
        }

        override fun setBinLogPropReader(
            prop: TypedProp.Scalar<*, *>,
            reader: BinLogPropReader?
        ): JSqlClient.Builder =
            setBinLogPropReader(prop.unwrap(), reader)

        override fun setBinLogPropReader(
            propType: Class<*>?,
            reader: BinLogPropReader?
        ): JSqlClient.Builder {
            if (propType == Void.TYPE) {
                throw IllegalArgumentException(
                    "Cannot set bin log reader for void type"
                )
            }
            if (propType != null) {
                if (reader != null) {
                    typeBinLogPropReaderMap[propType] = reader
                } else {
                    typeBinLogPropReaderMap.remove(propType)
                }
            }
            return this
        }

        override fun setForeignKeyEnabledByDefault(enabled: Boolean): JSqlClient.Builder {
            _isForeignKeyEnabledByDefault = enabled
            return this
        }

        override fun setTargetTransferable(targetTransferable: Boolean): JSqlClient.Builder {
            _targetTransferable = targetTransferable
            return this
        }

        override fun setDefaultTypeChangeAllowed(allowed: Boolean): JSqlClient.Builder {
            _defaultTypeChangeAllowed = allowed
            return this
        }

        override fun setDefaultSaveReturningEnabled(enabled: Boolean): JSqlClient.Builder {
            _defaultSaveReturningEnabled = enabled
            return this
        }

        override fun setDefaultSaveResultReadsAllProperties(
            readsAllProperties: Boolean
        ): JSqlClient.Builder {
            _defaultSaveResultReadsAllProperties = readsAllProperties
            return this
        }

        override fun setConstraintViolationTranslatable(translatable: Boolean): JSqlClient.Builder {
            _constraintViolationTranslatable = translatable
            return this
        }

        override fun addExceptionTranslator(translator: ExceptionTranslator<*>?): JSqlClient.Builder {
            if (translator != null) {
                exceptionTranslators.add(translator)
            }
            return this
        }

        override fun setExplicitBatchEnabled(enabled: Boolean): JSqlClient.Builder {
            _explicitBatchEnabled = enabled
            return this
        }

        override fun setDumbBatchAcceptable(acceptable: Boolean): JSqlClient.Builder {
            _dumbBatchAcceptable = acceptable
            return this
        }

        override fun addExceptionTranslators(
            translators: Collection<@JvmSuppressWildcards ExceptionTranslator<*>?>
        ): JSqlClient.Builder {
            for (translator in translators) {
                if (translator != null) {
                    exceptionTranslators.add(translator)
                }
            }
            return this
        }

        override fun addCustomizers(vararg customizers: Customizer?): JSqlClient.Builder {
            for (customizer in customizers) {
                if (customizer != null) {
                    this.customizers.add(customizer)
                }
            }
            return this
        }

        override fun addCustomizers(customizers: Collection<Customizer?>): JSqlClient.Builder {
            for (customizer in customizers) {
                if (customizer != null) {
                    this.customizers.add(customizer)
                }
            }
            return this
        }

        override fun addInitializers(vararg initializers: Initializer?): JSqlClient.Builder {
            for (initializer in initializers) {
                if (initializer != null) {
                    this.initializers.add(initializer)
                }
            }
            return this
        }

        override fun addInitializers(initializers: Collection<Initializer?>): JSqlClient.Builder {
            for (initializer in initializers) {
                if (initializer != null) {
                    this.initializers.add(initializer)
                }
            }
            return this
        }

        override fun setDatabaseValidationMode(mode: DatabaseValidationMode?): JSqlClient.Builder {
            _databaseValidationMode = Objects.requireNonNull(mode, "argument cannot be null")!!
            return this
        }

        override fun setAopProxyProvider(provider: AopProxyProvider?): JSqlClient.Builder {
            _aopProxyProvider = provider
            return this
        }

        override fun setMicroServiceName(microServiceName: String?): JSqlClient.Builder {
            _microServiceName = microServiceName ?: ""
            return this
        }

        override fun setMicroServiceExchange(exchange: MicroServiceExchange?): JSqlClient.Builder {
            _microServiceExchange = exchange
            return this
        }

        override fun build(): JSqlClient {
            if (_microServiceName.isNotEmpty() && _microServiceExchange == null) {
                throw IllegalStateException(
                    "The `microServiceExchange` must be configured when `microServiceName` is configured"
                )
            }
            for (customizer in customizers) {
                try {
                    customizer.customize(this)
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "Failed to execute customizer before create sql client",
                        ex
                    )
                }
            }
            val foreignKeyStrategy = when {
                !_dialect.isForeignKeySupported() -> ForeignKeyStrategy.FORCED_FAKE
                _isForeignKeyEnabledByDefault -> ForeignKeyStrategy.REAL
                else -> ForeignKeyStrategy.FAKE
            }
            val resolvedApplicationJsonCodec = _jsonCodec ?: JsonCodec.jsonCodec()
            val resolvedSerializedJsonCodec = _serializedJsonCodec ?: resolvedApplicationJsonCodec
            val resolvedBinLogJsonCodec = _binLogJsonCodec ?: resolvedApplicationJsonCodec
            val scalarProviderManager = ScalarProviderManager(
                typeScalarProviderMap,
                propScalarProviderMap,
                _propScalarProviderFactory,
                resolvedSerializedJsonCodec,
                serializedTypeJsonCodecMap,
                serializedPropJsonCodecMap,
                _defaultJsonProviderCreator,
                _defaultEnumStrategy,
                _dialect
            )
            val metadataStrategy = MetadataStrategy(
                _databaseSchemaStrategy,
                _databaseNamingStrategy,
                foreignKeyStrategy,
                _dialect,
                scalarProviderManager,
                _metaStringResolver
            )

            entityManager().validate(metadataStrategy)

            val filterManager = createFilterManager()
            validateAssociations(filterManager)

            createTriggers()
            val triggers = _triggers!!
            val caches = CachesImpl.of(
                cacheConfig,
                _microServiceName,
                entityManager(),
                triggers,
                filterManager,
                resolvedApplicationJsonCodec
            )
            val binLogParser = BinLogParser(
                resolvedBinLogJsonCodec,
                binLogPropReaderMap,
                typeBinLogPropReaderMap
            )
            val binLog = BinLogImpl(
                entityManager(),
                _microServiceName,
                metadataStrategy,
                binLogParser,
                triggers
            )
            val transientResolverManager = TransientResolverManager(
                _transientResolverProvider ?: DefaultTransientResolverProvider.INSTANCE,
                _aopProxyProvider
            )
            val generatorManager = GeneratorManager(
                idGeneratorMap,
                _userIdGeneratorProvider,
                _logicalDeletedValueGeneratorProvider,
                metadataStrategy
            )
            val sqlClient: JSqlClientImplementor = JSqlClientImpl(
                _connectionManager,
                _slaveConnectionManager,
                _dialect,
                _executor,
                _executorContextPrefixes,
                _sqlFormatter,
                resolvedApplicationJsonCodec,
                _defaultReferenceFetchType,
                _maxJoinFetchDepth,
                _zoneId,
                generatorManager,
                scalarProviderManager,
                _defaultBatchSize,
                _defaultListBatchSize,
                _defaultJdbcFetchSize,
                _defaultJdbcQueryTimeout,
                _inListPaddingEnabled,
                _expandedInListPaddingEnabled,
                _offsetOptimizingThreshold,
                _reverseSortOptimizationEnabled,
                _maxCommandJoinCount,
                _mutationTransactionRequired,
                _targetTransferable,
                _defaultTypeChangeAllowed,
                _defaultSaveReturningEnabled,
                _defaultSaveResultReadsAllProperties,
                _explicitBatchEnabled,
                _dumbBatchAcceptable,
                _constraintViolationTranslatable,
                ExceptionTranslator.of(exceptionTranslators),
                null,
                entityManager(),
                caches,
                triggers,
                _transactionTriggers,
                metadataStrategy,
                binLog,
                filterManager,
                _dissociationLogicalDeleteEnabled,
                transientResolverManager,
                _defaultDissociationActionCheckable,
                _idOnlyTargetCheckingLevel,
                DraftPreProcessorManager(processors),
                DraftInterceptorManager(interceptors),
                _microServiceName,
                _microServiceExchange
            )
            generatorManager.initialize(sqlClient)
            CachesImpl.initialize(caches, sqlClient)
            filterManager.initialize(sqlClient)
            binLogParser.initialize(sqlClient)
            transientResolverManager.initialize(sqlClient)
            triggers.initialize(sqlClient)
            val txTriggers = _transactionTriggers
            if (txTriggers != null && txTriggers !== triggers) {
                txTriggers.initialize(sqlClient)
            }
            for (initializer in initializers) {
                try {
                    initializer.initialize(sqlClient)
                } catch (ex: Exception) {
                    throw ExecutionException(
                        "Failed to execute initializer after create sql client",
                        ex
                    )
                }
            }
            validateDatabase(sqlClient)
            return sqlClient
        }

        private fun createTriggers() {
            if (_triggers == null) {
                when (_triggerType) {
                    TriggerType.TRANSACTION_ONLY -> {
                        _transactionTriggers = TriggersImpl(true)
                        _triggers = _transactionTriggers
                    }
                    TriggerType.BOTH -> {
                        _triggers = TriggersImpl(false)
                        _transactionTriggers = TriggersImpl(true)
                    }
                    else -> _triggers = TriggersImpl(false)
                }
            }
        }

        private fun createFilterManager(): FilterManager =
            FilterManager(
                _aopProxyProvider,
                LogicalDeletedFilterProvider(
                    _logicalDeletedBehavior,
                    emptyMap(),
                    emptyMap(),
                    _microServiceName
                ),
                filters,
                disabledFilters
            )

        private fun validateAssociations(filterManager: FilterManager) {
            for (type in entityManager().getAllTypes(_microServiceName)) {
                if (type.isEntity) {
                    for (prop in type.props.values) {
                        if (!prop.isNullable) {
                            val filters = filterManager.getFiltersAffectNullity(prop)
                            if (filters.isNotEmpty()) {
                                throw ModelException(
                                    "Illegal reference association property \"" +
                                        prop +
                                        "\", it must be nullable because the target type \"" +
                                        prop.targetType +
                                        "\" may be handled by filters: " +
                                        filters +
                                        ". If you only want let user cannot save null reference, " +
                                        "please specify the `inputNotNull` of " +
                                        (
                                            if ((prop.associationAnnotation!! as java.lang.annotation.Annotation).annotationType() == OneToOne::class.java) {
                                                OneToOne::class.java
                                            } else {
                                                ManyToOne::class.java
                                            }
                                        ).name +
                                        "; If you want to make a promise at the business level that " +
                                        "the association is not null to declare non-null reference, " +
                                        "you must ensure the above three points: " +
                                        "1. Let the filter implement a special empty interface: " +
                                        "AssociationIntegrityAssuranceFilter(java) or" +
                                        "KAssociationIntegrityAssuranceFilter(kotlin)" +
                                        "2. All filters on the associated object are association " +
                                        "integrity assurance filters" +
                                        "3. The current object applies all filters which have been" +
                                        "applied for associated object"
                                )
                            }
                        }
                    }
                }
            }
        }

        private fun validateDatabase(sqlClient: JSqlClient) {
            if (_databaseValidationMode != DatabaseValidationMode.NONE) {
                val validationException = sqlClient.validateDatabase()
                if (validationException != null) {
                    if (_databaseValidationMode == DatabaseValidationMode.ERROR) {
                        throw validationException
                    }
                    LOGGER.warn(validationException.message, validationException)
                }
            }
        }

        private fun entityManager(): EntityManager {
            var em = _userEntityManager
            if (em == null) {
                em = _defaultEntityManager
                if (em == null) {
                    em = EntityManager.fromResources(null, null)
                    _defaultEntityManager = em
                }
            }
            return em
        }

        companion object {

            private val LOGGER = LoggerFactory.getLogger(BuilderImpl::class.java)
        }
    }
}
