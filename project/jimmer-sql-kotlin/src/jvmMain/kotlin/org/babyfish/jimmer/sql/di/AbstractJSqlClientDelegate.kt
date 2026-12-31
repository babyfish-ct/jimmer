package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.Input
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.Associations
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.DraftPreProcessor
import org.babyfish.jimmer.sql.Entities
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.BatchEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.BatchSaveResult
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteResult
import org.babyfish.jimmer.sql.ast.mutation.MutableDelete
import org.babyfish.jimmer.sql.ast.mutation.MutableInsert
import org.babyfish.jimmer.sql.ast.mutation.MutableUpdate
import org.babyfish.jimmer.sql.ast.mutation.MutableUpsert
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.SimpleEntitySaveCommand
import org.babyfish.jimmer.sql.ast.mutation.SimpleSaveResult
import org.babyfish.jimmer.sql.ast.query.MutableBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRecursiveBaseQuery
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.RecursiveRef
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.cache.CacheOperator
import org.babyfish.jimmer.sql.cache.Caches
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.event.Triggers
import org.babyfish.jimmer.sql.event.binlog.BinLog
import org.babyfish.jimmer.sql.exception.DatabaseValidationException
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.filter.FilterConfig
import org.babyfish.jimmer.sql.filter.Filters
import org.babyfish.jimmer.sql.loader.graphql.Loaders
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.ConnectionManager
import org.babyfish.jimmer.sql.runtime.EntityManager
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.IdOnlyTargetCheckingLevel
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MicroServiceExchange
import org.babyfish.jimmer.sql.runtime.Reader
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import org.babyfish.jimmer.sql.runtime.SqlFormatter
import org.babyfish.jimmer.sql.transaction.Propagation
import java.time.ZoneId
import java.util.function.Consumer
import java.util.function.Supplier

abstract class AbstractJSqlClientDelegate : JSqlClientImplementor {

    protected abstract fun sqlClient(): JSqlClientImplementor

    override val generatorContext: GeneratorContext
        get() = sqlClient().generatorContext

    override fun <T : TableProxy<*>> createQuery(table: T): MutableRootQuery<T> =
        sqlClient().createQuery(table)

    override fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>> createQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableRootQuery<AssociationTable<SE, ST, TE, TT>> =
        sqlClient().createQuery(table)

    override fun <T : BaseTable> createQuery(baseTable: T): MutableRootQuery<T> =
        sqlClient().createQuery(baseTable)

    override fun createBaseQuery(): MutableBaseQuery =
        sqlClient().createBaseQuery()

    override fun createBaseQuery(table: TableProxy<*>): MutableBaseQuery =
        sqlClient().createBaseQuery(table)

    override fun createBaseQuery(table: AssociationTable<*, *, *, *>): MutableBaseQuery =
        sqlClient().createBaseQuery(table)

    override fun createBaseQuery(table: BaseTable): MutableBaseQuery =
        sqlClient().createBaseQuery(table)

    override fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinLambda: WeakJoin<T, R>
    ): MutableRecursiveBaseQuery<R> =
        sqlClient().createBaseQuery(table, recursiveRef, weakJoinLambda)

    override fun <T : TableProxy<*>, R : TableLike<*>> createBaseQuery(
        table: T,
        recursiveRef: RecursiveRef<R>,
        weakJoinType: Class<out WeakJoin<T, R>>
    ): MutableRecursiveBaseQuery<R> =
        sqlClient().createBaseQuery(table, recursiveRef, weakJoinType)

    override fun createUpdate(table: TableProxy<*>): MutableUpdate =
        sqlClient().createUpdate(table)

    override fun createDelete(table: TableProxy<*>): MutableDelete =
        sqlClient().createDelete(table)

    override fun <S : TableLike<*>> createInsert(target: TableProxy<*>, source: S): MutableInsert<S> =
        sqlClient().createInsert(target, source)

    override fun <S : TableLike<*>> createInsert(
        target: AssociationTable<*, *, *, *>,
        source: S
    ): MutableInsert<S> =
        sqlClient().createInsert(target, source)

    override fun <S : TableLike<*>> createUpsert(target: TableProxy<*>, source: S): MutableUpsert<S> =
        sqlClient().createUpsert(target, source)

    override val entities: Entities
        get() = sqlClient().entities

    override val triggers: Triggers
        get() = sqlClient().triggers

    override fun getTriggers(transaction: Boolean): Triggers =
        sqlClient().getTriggers(transaction)

    override fun getAssociations(prop: TypedProp.Association<*, *>): Associations =
        sqlClient().getAssociations(prop)

    override fun getAssociations(immutableProp: ImmutableProp): Associations =
        sqlClient().getAssociations(immutableProp)

    override fun getAssociations(associationType: AssociationType): Associations =
        sqlClient().getAssociations(associationType)

    override val caches: Caches
        get() = sqlClient().caches

    override fun getDefaultValueRef(prop: ImmutableProp): Ref<Any>? =
        sqlClient().getDefaultValueRef(prop)

    override val jsonCodec: JsonCodec
        get() = sqlClient().jsonCodec

    override val filters: Filters
        get() = sqlClient().filters

    override val binLog: BinLog
        get() = sqlClient().binLog

    override fun <T> findById(type: Class<T>, id: Any): T? =
        sqlClient().findById(type, id)

    override fun <E> findById(fetcher: Fetcher<E>, id: Any): E? =
        sqlClient().findById(fetcher, id)

    override fun <T> findByIds(type: Class<T>, ids: Iterable<*>): List<T> =
        sqlClient().findByIds(type, ids)

    override fun <E> findByIds(fetcher: Fetcher<E>, ids: Iterable<*>): List<E> =
        sqlClient().findByIds(fetcher, ids)

    override fun <K, V> findMapByIds(
        type: Class<V>,
        ids: Iterable<@JvmSuppressWildcards K>
    ): Map<K, V> =
        sqlClient().findMapByIds(type, ids)

    override fun <K, V> findMapByIds(
        fetcher: Fetcher<V>,
        ids: Iterable<@JvmSuppressWildcards K>
    ): Map<K, V> =
        sqlClient().findMapByIds(fetcher, ids)

    override fun <E : Any> saveCommand(entity: E): SimpleEntitySaveCommand<E> =
        sqlClient().saveCommand(entity)

    override fun <E : Any> saveCommand(input: Input<E>): SimpleEntitySaveCommand<E> =
        sqlClient().saveCommand(input)

    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<@JvmSuppressWildcards E>
    ): BatchEntitySaveCommand<E> =
        sqlClient().saveEntitiesCommand(entities)

    override fun <E : Any> saveInputsCommand(inputs: Iterable<Input<E>>): BatchEntitySaveCommand<E> =
        sqlClient().saveInputsCommand(inputs)

    override fun <E : Any> save(
        entity: E,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): SimpleSaveResult<E> =
        sqlClient().save(entity, mode, associatedMode)

    override fun <E : Any> save(entity: E): SimpleSaveResult<E> =
        sqlClient().save(entity)

    override fun <E : Any> save(
        input: Input<E>,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): SimpleSaveResult<E> =
        sqlClient().save(input, mode, associatedMode)

    override fun <E : Any> save(input: Input<E>): SimpleSaveResult<E> =
        sqlClient().save(input)

    override fun <E : Any> saveEntities(
        entities: Iterable<@JvmSuppressWildcards E>
    ): BatchSaveResult<E> =
        sqlClient().saveEntities(entities)

    override fun <E : Any> saveInputs(
        inputs: Iterable<Input<E>>,
        mode: SaveMode,
        associatedMode: AssociatedSaveMode
    ): BatchSaveResult<E> =
        sqlClient().saveInputs(inputs, mode, associatedMode)

    override fun <E : Any> saveInputs(inputs: Iterable<Input<E>>): BatchSaveResult<E> =
        sqlClient().saveInputs(inputs)

    override fun deleteById(type: Class<*>, id: Any, mode: DeleteMode): DeleteResult =
        sqlClient().deleteById(type, id, mode)

    override fun deleteById(type: Class<*>, id: Any): DeleteResult =
        sqlClient().deleteById(type, id)

    override fun deleteByIds(type: Class<*>, ids: Iterable<*>, mode: DeleteMode?): DeleteResult =
        sqlClient().deleteByIds(type, ids, mode)

    override fun deleteByIds(type: Class<*>, ids: Iterable<*>): DeleteResult =
        sqlClient().deleteByIds(type, ids)

    override fun <R> transaction(propagation: Propagation, block: Supplier<R>): R =
        sqlClient().transaction(propagation, block)

    override fun validateDatabase(): DatabaseValidationException? =
        sqlClient().validateDatabase()

    override fun createSubQuery(table: TableProxy<*>): MutableSubQuery =
        sqlClient().createSubQuery(table)

    override fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>> createAssociationSubQuery(
        table: AssociationTable<SE, ST, TE, TT>
    ): MutableSubQuery =
        sqlClient().createAssociationSubQuery(table)

    override val connectionManager: ConnectionManager
        get() = sqlClient().connectionManager

    override fun getSlaveConnectionManager(forUpdate: Boolean): ConnectionManager =
        sqlClient().getSlaveConnectionManager(forUpdate)

    override val dialect: Dialect
        get() = sqlClient().dialect

    override val executor: Executor
        get() = sqlClient().executor

    override val entityManager: EntityManager
        get() = sqlClient().entityManager

    override val metadataStrategy: MetadataStrategy
        get() = sqlClient().metadataStrategy

    override val executorContextPrefixes: List<String>?
        get() = sqlClient().executorContextPrefixes

    override val sqlFormatter: SqlFormatter
        get() = sqlClient().sqlFormatter

    override val cacheOperator: CacheOperator
        get() = sqlClient().cacheOperator

    override val triggerType: TriggerType
        get() = sqlClient().triggerType

    override fun <T, S> getScalarProvider(scalarType: Class<T>): ScalarProvider<T, S>? =
        sqlClient().getScalarProvider(scalarType)

    override fun <T, S> getScalarProvider(prop: TypedProp<T, *>): ScalarProvider<T, S>? =
        sqlClient().getScalarProvider(prop)

    override fun <T, S> getScalarProvider(prop: ImmutableProp): ScalarProvider<T, S>? =
        sqlClient().getScalarProvider(prop)

    override val defaultReferenceFetchType: ReferenceFetchType
        get() = sqlClient().defaultReferenceFetchType

    override val defaultJdbcFetchSize: Int?
        get() = sqlClient().defaultJdbcFetchSize

    override val defaultJdbcQueryTimeout: Int?
        get() = sqlClient().defaultJdbcQueryTimeout

    override val maxJoinFetchDepth: Int
        get() = sqlClient().maxJoinFetchDepth

    override val zoneId: ZoneId
        get() = sqlClient().zoneId

    override val defaultBatchSize: Int
        get() = sqlClient().defaultBatchSize

    override val defaultListBatchSize: Int
        get() = sqlClient().defaultListBatchSize

    override val isInListPaddingEnabled: Boolean
        get() = sqlClient().isInListPaddingEnabled

    override val isExpandedInListPaddingEnabled: Boolean
        get() = sqlClient().isExpandedInListPaddingEnabled

    override val offsetOptimizingThreshold: Int
        get() = sqlClient().offsetOptimizingThreshold

    override val isReverseSortOptimizationEnabled: Boolean
        get() = sqlClient().isReverseSortOptimizationEnabled

    override val maxCommandJoinCount: Int
        get() = sqlClient().maxCommandJoinCount

    override val isTargetTransferable: Boolean
        get() = sqlClient().isTargetTransferable

    override val isDefaultTypeChangeAllowed: Boolean
        get() = sqlClient().isDefaultTypeChangeAllowed

    override val isDefaultSaveReturningEnabled: Boolean
        get() = sqlClient().isDefaultSaveReturningEnabled

    override val isDefaultSaveResultReadsAllProperties: Boolean
        get() = sqlClient().isDefaultSaveResultReadsAllProperties

    override fun isBatchForbidden(dumbBatchAcceptable: Boolean): Boolean =
        sqlClient().isBatchForbidden(dumbBatchAcceptable)

    override fun isUpsertWithUniqueConstraintSupported(type: ImmutableType): Boolean =
        sqlClient().isUpsertWithUniqueConstraintSupported(type)

    override val isConstraintViolationTranslatable: Boolean
        get() = sqlClient().isConstraintViolationTranslatable

    override val isMutationTransactionRequired: Boolean
        get() = sqlClient().isMutationTransactionRequired

    override val isDissociationLogicalDeleteEnabled: Boolean
        get() = sqlClient().isDissociationLogicalDeleteEnabled

    override val exceptionTranslator: ExceptionTranslator<Exception>?
        get() = sqlClient().exceptionTranslator

    override fun getResolver(prop: ImmutableProp): TransientResolver<*, *>? =
        sqlClient().getResolver(prop)

    override val transientResolverProvider: StrategyProvider<TransientResolver<*, *>>
        get() = sqlClient().transientResolverProvider

    override val isDefaultDissociationActionCheckable: Boolean
        get() = sqlClient().isDefaultDissociationActionCheckable

    override val idOnlyTargetCheckingLevel: IdOnlyTargetCheckingLevel
        get() = sqlClient().idOnlyTargetCheckingLevel

    override fun getDraftPreProcessor(type: ImmutableType): DraftPreProcessor<*>? =
        sqlClient().getDraftPreProcessor(type)

    override fun getDraftInterceptor(type: ImmutableType): DraftInterceptor<*, *>? =
        sqlClient().getDraftInterceptor(type)

    override fun getReader(type: Class<*>): Reader<*>? =
        sqlClient().getReader(type)

    override fun getViewReader(metadata: DtoMetadata<*, *>): Reader<*>? =
        sqlClient().getViewReader(metadata)

    override fun getReader(type: ImmutableType): Reader<*>? =
        sqlClient().getReader(type)

    override fun getReader(prop: ImmutableProp): Reader<*>? =
        sqlClient().getReader(prop)

    override val microServiceName: String
        get() = sqlClient().microServiceName

    override val microServiceExchange: MicroServiceExchange?
        get() = sqlClient().microServiceExchange

    override fun caches(block: Consumer<CacheDisableConfig>): JSqlClientImplementor =
        sqlClient().caches(block)

    override fun filters(block: Consumer<FilterConfig>): JSqlClientImplementor =
        sqlClient().filters(block)

    override fun disableSlaveConnectionManager(): JSqlClientImplementor =
        sqlClient().disableSlaveConnectionManager()

    override fun executor(executor: Executor?): JSqlClientImplementor =
        sqlClient().executor(executor)

    override val loaders: Loaders
        get() = sqlClient().loaders
}
