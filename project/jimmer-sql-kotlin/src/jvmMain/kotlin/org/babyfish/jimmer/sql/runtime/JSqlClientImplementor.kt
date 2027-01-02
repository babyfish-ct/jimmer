package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.DraftPreProcessor
import org.babyfish.jimmer.sql.JSqlClient
import org.babyfish.jimmer.sql.TransientResolver
import org.babyfish.jimmer.sql.cache.CacheDisableConfig
import org.babyfish.jimmer.sql.cache.CacheOperator
import org.babyfish.jimmer.sql.di.StrategyProvider
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.filter.FilterConfig
import org.babyfish.jimmer.sql.loader.graphql.Loaders
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import java.time.ZoneId
import java.util.function.Consumer

interface JSqlClientImplementor : JSqlClient {

    val connectionManager: ConnectionManager

    fun getSlaveConnectionManager(forUpdate: Boolean): ConnectionManager

    val dialect: Dialect

    val executor: Executor

    val entityManager: EntityManager

    val metadataStrategy: MetadataStrategy

    val executorContextPrefixes: List<String>?

    val sqlFormatter: SqlFormatter

    val cacheOperator: CacheOperator

    val triggerType: TriggerType

    fun getDefaultValueRef(prop: ImmutableProp): Ref<Any>? =
        prop.getDefaultValueRef(jsonCodec)

    fun <T, S> getScalarProvider(scalarType: Class<T>): ScalarProvider<T, S>?

    fun <T, S> getScalarProvider(prop: TypedProp<T, *>): ScalarProvider<T, S>?

    fun <T, S> getScalarProvider(prop: ImmutableProp): ScalarProvider<T, S>?

    val defaultReferenceFetchType: ReferenceFetchType

    val maxJoinFetchDepth: Int

    val zoneId: ZoneId

    val generatorContext: GeneratorContext

    val defaultBatchSize: Int

    val defaultListBatchSize: Int

    override val defaultJdbcFetchSize: Int?

    override val defaultJdbcQueryTimeout: Int?

    val isInListPaddingEnabled: Boolean

    val isExpandedInListPaddingEnabled: Boolean

    val offsetOptimizingThreshold: Int

    val isReverseSortOptimizationEnabled: Boolean

    val maxCommandJoinCount: Int

    val isTargetTransferable: Boolean

    val isDefaultTypeChangeAllowed: Boolean

    val isDefaultSaveReturningEnabled: Boolean

    val isDefaultSaveResultReadsAllProperties: Boolean

    fun isBatchForbidden(dumbBatchAcceptable: Boolean): Boolean

    fun isUpsertWithUniqueConstraintSupported(type: ImmutableType): Boolean

    val isConstraintViolationTranslatable: Boolean

    val isMutationTransactionRequired: Boolean

    val isDissociationLogicalDeleteEnabled: Boolean

    val exceptionTranslator: ExceptionTranslator<Exception>?

    fun getResolver(prop: ImmutableProp): TransientResolver<*, *>?

    val transientResolverProvider: StrategyProvider<TransientResolver<*, *>>

    val isDefaultDissociationActionCheckable: Boolean

    val idOnlyTargetCheckingLevel: IdOnlyTargetCheckingLevel

    fun getDraftPreProcessor(type: ImmutableType): DraftPreProcessor<*>?

    fun getDraftInterceptor(type: ImmutableType): DraftInterceptor<*, *>?

    fun getReader(type: Class<*>): Reader<*>?

    fun getViewReader(metadata: DtoMetadata<*, *>): Reader<*>?

    fun getReader(type: ImmutableType): Reader<*>?

    fun getReader(prop: ImmutableProp): Reader<*>?

    val microServiceName: String

    val microServiceExchange: MicroServiceExchange?

    override fun caches(block: Consumer<CacheDisableConfig>): JSqlClientImplementor

    override fun filters(block: Consumer<FilterConfig>): JSqlClientImplementor

    override fun disableSlaveConnectionManager(): JSqlClientImplementor

    override fun executor(executor: Executor?): JSqlClientImplementor

    val loaders: Loaders

    interface Builder : JSqlClient.Builder {

        val connectionManager: ConnectionManager?

        val dialect: Dialect
    }
}

actual typealias SqlClientImplementor = JSqlClientImplementor
