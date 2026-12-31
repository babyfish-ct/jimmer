package org.babyfish.jimmer.sql

import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.lang.OldChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.mutation.*
import org.babyfish.jimmer.sql.ast.query.MutableBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRecursiveBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.SubQueryProvider
import org.babyfish.jimmer.sql.ast.table.*
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.cache.*
import org.babyfish.jimmer.sql.di.AopProxyProvider
import org.babyfish.jimmer.sql.di.LogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.TransientResolverProvider
import org.babyfish.jimmer.sql.di.UserIdGeneratorProvider
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.event.binlog.BinLogPropReader
import org.babyfish.jimmer.sql.exception.DatabaseValidationException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.filter.Filter
import org.babyfish.jimmer.sql.filter.FilterConfig
import org.babyfish.jimmer.sql.filter.Filters
import org.babyfish.jimmer.sql.meta.DatabaseNamingStrategy
import org.babyfish.jimmer.sql.meta.DatabaseSchemaStrategy
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.MetaStringResolver
import org.babyfish.jimmer.sql.runtime.*
import org.babyfish.jimmer.sql.transaction.Propagation
import java.time.ZoneId
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier

interface JSqlClient : SubQueryProvider, SaveOperations {

    fun <T : TableProxy<*>> createQuery(table: T): MutableRootQuery<T>

    fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>> createQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableRootQuery<AssociationTable<SE, ST, TE, TT>>

    fun <T : BaseTable> createQuery(baseTable: T): MutableRootQuery<T>

    fun createBaseQuery(): MutableBaseQuery

    fun createBaseQuery(table: TableProxy<*>): MutableBaseQuery

    fun createBaseQuery(table: AssociationTable<*, *, *, *>): MutableBaseQuery

    fun createBaseQuery(table: BaseTable): MutableBaseQuery

    fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinLambda: WeakJoin<T, R>
    ): MutableRecursiveBaseQuery<R>

    fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinType: Class<out WeakJoin<T, R>>
    ): MutableRecursiveBaseQuery<R>

    fun createUpdate(table: TableProxy<*>): MutableUpdate

    fun createDelete(table: TableProxy<*>): MutableDelete

    fun <S : TableLike<*>> createInsert(target: TableProxy<*>, source: S): MutableInsert<S>

    fun <S : TableLike<*>> createInsert(target: AssociationTable<*, *, *, *>, source: S): MutableInsert<S>

    fun <S : TableLike<*>> createUpsert(target: TableProxy<*>, source: S): MutableUpsert<S>

    /**
     * @deprecated Use [createQuery].
     */
    @Deprecated("Use createQuery(AssociationTable).")
    fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>> createAssociationQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableRootQuery<AssociationTable<SE, ST, TE, TT>> = createQuery(table)

    val entities: Entities

    /**
     * This method is equivalent to `getTriggers(false)`
     */
    val triggers: Triggers

    /**
     * - If trigger type is `BINLOG_ONLY`
     *   - If `transaction` is true, throws exception
     *   - If `transaction` is false, return binlog trigger
     * - If trigger type is `TRANSACTION_ONLY`, returns transaction trigger
     *   no matter what the `transaction` is
     * - If trigger type is `BOTH`
     *   - If `transaction` is true, return transaction trigger
     *   - If `transaction` is false, return binlog trigger
     *     Note that the objects returned by different parameters are independent of each other.
     *
     * @param transaction
     * @return Trigger
     */
    fun getTriggers(transaction: Boolean): Triggers

    fun getAssociations(prop: TypedProp.Association<*, *>): Associations

    fun getAssociations(immutableProp: ImmutableProp): Associations

    fun getAssociations(associationType: AssociationType): Associations

    val caches: Caches

    val defaultJdbcFetchSize: Int?

    val defaultJdbcQueryTimeout: Int?

    val jsonCodec: JsonCodec

    val filters: Filters

    val binLog: BinLog

    @NewChain
    fun caches(block: Consumer<CacheDisableConfig>): JSqlClient

    @NewChain
    fun filters(block: Consumer<FilterConfig>): JSqlClient

    @NewChain
    fun disableSlaveConnectionManager(): JSqlClient

    @NewChain
    fun executor(executor: Executor?): JSqlClient

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findById(type: Class<T>, id: Any): T? =
        entities.findById(type, id)

    fun <E> findById(fetcher: Fetcher<E>, id: Any): E? =
        entities.findById(fetcher, id)

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findOneById(type: Class<T>, id: Any): T =
        entities.findOneById(type, id)

    fun <E> findOneById(fetcher: Fetcher<E>, id: Any): E =
        entities.findOneById(fetcher, id)

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <T> findByIds(type: Class<T>, ids: Iterable<*>): List<T> =
        entities.findByIds(type, ids)

    fun <E> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E> =
        entities.findByIds(fetcher, ids)

    /**
     * @param [T] Entity type or output DTO type
     */
    fun <K, T> findMapByIds(
        type: Class<T>,
        ids: Iterable<@JvmSuppressWildcards K>
    ): Map<K, T> =
        entities.findMapByIds(type, ids)

    fun <K, V> findMapByIds(
        fetcher: Fetcher<V>,
        ids: Iterable<@JvmSuppressWildcards K>
    ): Map<K, V> =
        entities.findMapByIds(fetcher, ids)

    override fun <E : Any> saveCommand(entity: E): SimpleEntitySaveCommand<E> =
        entities.saveCommand(entity)

    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<@JvmSuppressWildcards E>
    ): BatchEntitySaveCommand<E> =
        this.entities.saveEntitiesCommand(entities)

    fun deleteById(type: Class<*>, id: Any, mode: DeleteMode): DeleteResult =
        entities.delete(type, id, mode)

    fun deleteById(type: Class<*>, id: Any): DeleteResult =
        entities.delete(type, id, DeleteMode.AUTO)

    fun deleteByIds(type: Class<*>, ids: Iterable<*>, mode: DeleteMode?): DeleteResult =
        entities.deleteAll(type, ids, mode)

    fun deleteByIds(type: Class<*>, ids: Iterable<*>): DeleteResult =
        entities.deleteAll(type, ids, DeleteMode.AUTO)

    /**
     * Execute a transaction by the default propagation behavior [Propagation.REQUIRED]
     *
     * @param block The action to be executed in transaction
     * @return The result of transaction
     */
    fun <R> transaction(block: Supplier<R>): R =
        transaction(Propagation.REQUIRED, block)

    /**
     * Execute a transaction by the specified [Propagation] behavior
     *
     * @param propagation The propagation behavior
     * @param block       The action to be executed in transaction
     * @return The result of transaction
     */
    fun <R> transaction(propagation: Propagation, block: Supplier<R>): R

    /**
     * Validate the database manually.
     *
     * If there are any database validation errors, the relevant exceptions will be
     * returned as the result of this method instead of being thrown directly.
     *
     * @return The validation error or null
     */
    fun validateDatabase(): DatabaseValidationException?

    interface Builder {

        companion object {

            const val DEFAULT_BATCH_SIZE = 128

            const val DEFAULT_LIST_BATCH_SIZE = 16
        }

        @OldChain
        fun setConnectionManager(connectionManager: ConnectionManager?): Builder

        @OldChain
        fun setSlaveConnectionManager(connectionManager: ConnectionManager?): Builder

        @OldChain
        fun setDialect(dialect: Dialect?): Builder

        @OldChain
        fun setExecutor(executor: Executor?): Builder

        /**
         * If this option is configured, when jimmer calls back
         * `org.babyfish.jimmer.sql.runtime.Executor.execute` before executing SQL,
         * it will check the stack trace information of the current thread.
         *
         * If the SQL logging configuration is enabled at the same time, when a SQL statement is caused by
         * the business you care about, the business call frame will be printed together with the SQL log.
         */
        @OldChain
        fun setExecutorContextPrefixes(prefixes: Collection<@JvmSuppressWildcards String?>?): Builder

        @OldChain
        fun setSqlFormatter(formatter: SqlFormatter?): Builder

        @OldChain
        fun setDefaultReferenceFetchType(defaultReferenceFetchType: ReferenceFetchType?): Builder

        @OldChain
        fun setMaxJoinFetchDepth(maxJoinFetchDepth: Int): Builder

        @OldChain
        fun setZoneId(zoneId: ZoneId?): Builder

        @OldChain
        fun setUserIdGeneratorProvider(userIdGeneratorProvider: UserIdGeneratorProvider?): Builder

        @OldChain
        fun setLogicalDeletedValueGeneratorProvider(
            logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider?
        ): Builder

        @OldChain
        fun setTransientResolverProvider(transientResolverProvider: TransientResolverProvider?): Builder

        @OldChain
        fun setIdGenerator(idGenerator: IdGenerator?): Builder

        @OldChain
        fun setIdGenerator(entityType: Class<*>?, idGenerator: IdGenerator?): Builder

        @OldChain
        fun addScalarProvider(scalarProvider: ScalarProvider<*, *>): Builder

        @OldChain
        fun setScalarProvider(prop: TypedProp<*, *>?, scalarProvider: ScalarProvider<*, *>?): Builder

        @OldChain
        fun setScalarProvider(prop: ImmutableProp?, scalarProvider: ScalarProvider<*, *>?): Builder

        @OldChain
        fun addPropScalarProviderFactory(factory: PropScalarProviderFactory?): Builder

        @OldChain
        fun setJsonCodec(jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setDefaultSerializedTypeJsonCodec(jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setSerializedTypeJsonCodec(type: Class<*>?, jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setSerializedPropJsonCodec(prop: TypedProp<*, *>?, jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setSerializedPropJsonCodec(prop: ImmutableProp?, jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setDefaultJsonProviderCreator(
            creator: Function<ImmutableProp?, ScalarProvider<*, *>?>?
        ): Builder

        @OldChain
        fun setDefaultEnumStrategy(strategy: EnumType.Strategy?): Builder

        @OldChain
        fun setDatabaseSchemaStrategy(strategy: DatabaseSchemaStrategy?): Builder

        @OldChain
        fun setDatabaseNamingStrategy(strategy: DatabaseNamingStrategy?): Builder

        @OldChain
        fun setMetaStringResolver(resolver: MetaStringResolver?): Builder

        @OldChain
        fun setDefaultBatchSize(size: Int): Builder

        @OldChain
        fun setDefaultListBatchSize(size: Int): Builder

        @OldChain
        fun setDefaultJdbcFetchSize(fetchSize: Int?): Builder

        @OldChain
        fun setDefaultJdbcQueryTimeout(queryTimeout: Int?): Builder

        @OldChain
        fun setInListPaddingEnabled(enabled: Boolean): Builder

        @OldChain
        fun setExpandedInListPaddingEnabled(enabled: Boolean): Builder

        /**
         * For RDBMS, pagination is slow if `offset` is large, especially for MySQL.
         *
         * @return An integer which is greater than 0
         */
        @OldChain
        fun setOffsetOptimizingThreshold(threshold: Int): Builder

        @OldChain
        fun setReverseSortOptimizationEnabled(enabled: Boolean): Builder

        @OldChain
        fun setMaxCommandJoinCount(maxCommandJoinCount: Int): Builder

        @OldChain
        fun setMutationTransactionRequired(required: Boolean): Builder

        /**
         * Under normal circumstances, users do not need to set the entity manager.
         *
         * This configuration is for compatibility with version 0.7.47 and earlier.
         */
        @OldChain
        fun setEntityManager(entityManager: EntityManager?): Builder

        @OldChain
        fun setCaches(block: Consumer<CacheConfig>): Builder

        @OldChain
        fun setCacheFactory(cacheFactory: CacheFactory?): Builder

        /** Create the cache factory with the JSON codec selected for this SQL client. */
        @OldChain
        fun setCacheFactoryProvider(provider: Function<JsonCodec, CacheFactory>): Builder =
            setCaches { cfg -> cfg.setCacheFactoryProvider(provider) }

        @OldChain
        fun setCacheOperator(cacheOperator: CacheOperator?): Builder

        @OldChain
        fun addCacheAbandonedCallback(callback: CacheAbandonedCallback?): Builder

        @OldChain
        fun addCacheAbandonedCallbacks(callbacks: Collection<CacheAbandonedCallback?>): Builder

        @OldChain
        fun setTriggerType(triggerType: TriggerType?): Builder

        @OldChain
        fun setDissociationLogicalDeleteEnabled(enabled: Boolean): Builder

        @OldChain
        fun setLogicalDeletedBehavior(behavior: LogicalDeletedBehavior?): Builder

        @OldChain
        fun addFilters(vararg filters: Filter<*>): Builder

        @OldChain
        fun addFilters(filters: Collection<Filter<*>?>): Builder

        @OldChain
        fun addDisabledFilters(vararg filters: Filter<*>): Builder

        @OldChain
        fun addDisabledFilters(filters: Collection<Filter<*>?>): Builder

        @OldChain
        fun setDefaultDissociateActionCheckable(checkable: Boolean): Builder

        @OldChain
        fun setIdOnlyTargetCheckingLevel(checkingLevel: IdOnlyTargetCheckingLevel?): Builder

        @OldChain
        fun addDraftPreProcessor(processor: DraftPreProcessor<*>?): Builder

        @OldChain
        fun addDraftPreProcessors(vararg processors: DraftPreProcessor<*>): Builder

        @OldChain
        fun addDraftPreProcessors(
            processors: Collection<@JvmSuppressWildcards DraftPreProcessor<*>?>
        ): Builder

        @OldChain
        fun addDraftInterceptor(interceptor: DraftInterceptor<*, *>?): Builder

        @OldChain
        fun addDraftInterceptors(vararg interceptors: DraftInterceptor<*, *>): Builder

        @OldChain
        fun addDraftInterceptors(
            interceptors: Collection<DraftInterceptor<*, *>?>
        ): Builder

        fun setDefaultBinLogJsonCodec(jsonCodec: JsonCodec?): Builder

        @OldChain
        fun setBinLogPropReader(prop: ImmutableProp, reader: BinLogPropReader?): Builder

        @OldChain
        fun setBinLogPropReader(prop: TypedProp.Scalar<*, *>, reader: BinLogPropReader?): Builder

        @OldChain
        fun setBinLogPropReader(propType: Class<*>?, reader: BinLogPropReader?): Builder

        @OldChain
        fun setForeignKeyEnabledByDefault(enabled: Boolean): Builder

        @OldChain
        fun setTargetTransferable(targetTransferable: Boolean): Builder

        @OldChain
        fun setDefaultTypeChangeAllowed(allowed: Boolean): Builder

        @OldChain
        fun setDefaultSaveReturningEnabled(enabled: Boolean): Builder

        @OldChain
        fun setDefaultSaveResultReadsAllProperties(readsAllProperties: Boolean): Builder

        /**
         * Specify whether SQL constraint violations should be investigated and
         * translated by Jimmer into higher-level save exceptions, such as
         * [org.babyfish.jimmer.sql.exception.SaveException.NotUnique].
         */
        @OldChain
        fun setConstraintViolationTranslatable(translatable: Boolean): Builder

        @OldChain
        fun addExceptionTranslator(translator: ExceptionTranslator<*>?): Builder

        /**
         * Specify configuration for MySql,
         * Please set it true when the database is MySql and
         * `rewriteBatchedStatements=true` is specified in connection string
         */
        @OldChain
        fun setExplicitBatchEnabled(enabled: Boolean): Builder

        @OldChain
        fun setDumbBatchAcceptable(acceptable: Boolean): Builder

        @OldChain
        fun addExceptionTranslators(
            translators: Collection<@JvmSuppressWildcards ExceptionTranslator<*>?>
        ): Builder

        @OldChain
        fun addCustomizers(vararg customizers: Customizer?): Builder

        @OldChain
        fun addCustomizers(customizers: Collection<Customizer?>): Builder

        @OldChain
        fun addInitializers(vararg initializers: Initializer?): Builder

        @OldChain
        fun addInitializers(initializers: Collection<Initializer?>): Builder

        @OldChain
        fun setDatabaseValidationMode(mode: DatabaseValidationMode?): Builder

        @OldChain
        fun setAopProxyProvider(provider: AopProxyProvider?): Builder

        @OldChain
        fun setMicroServiceName(microServiceName: String?): Builder

        @OldChain
        fun setMicroServiceExchange(exchange: MicroServiceExchange?): Builder

        fun build(): JSqlClient
    }

    companion object {

        @JvmStatic
        fun newBuilder(): Builder = JSqlClientImpl.BuilderImpl()
    }
}

actual typealias SqlClient = JSqlClient

actual typealias SqlClientBuilder = JSqlClient.Builder
