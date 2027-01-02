package org.babyfish.jimmer.sql

import org.babyfish.jimmer.sql.cache.CacheConfig
import org.babyfish.jimmer.sql.ast.expr.DeleteBuilder
import org.babyfish.jimmer.sql.ast.expr.InsertBuilder
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.expr.UpdateBuilder
import org.babyfish.jimmer.sql.ast.expr.UpsertBuilder
import org.babyfish.jimmer.sql.client.CommonSqlClient
import org.babyfish.jimmer.sql.client.SqlClientBuilder
import org.babyfish.jimmer.sql.client.SqlClientConfiguration
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.SimpleDbTransactionManager
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlPreviewResult
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.dialect.sql.DefaultSqlDialect
import org.babyfish.jimmer.sql.dialect.sql.SqlDialect
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor
import org.babyfish.jimmer.sql.event.TriggerType

actual interface SqlClient : org.babyfish.jimmer.sql.ast.mutation.SaveOperations {

    val microServiceName: String?
        get() = configuration.microServiceName

    val dialect: SqlDialect
        get() = configuration.dialect

    val configuration: SqlClientConfiguration
        get() = throw IllegalStateException("No SQL client configuration is available")

    fun preview(command: SqlCommand): SqlPreviewResult =
        CommonSqlClient(configuration).preview(command)

    fun executeUpdate(command: SqlCommand): Int =
        CommonSqlClient(configuration).executeUpdate(command)

    fun <T> executeQueryList(
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): List<T> = CommonSqlClient(configuration).executeQueryList(command, mapper)

    fun <T> executeQuery(
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? = CommonSqlClient(configuration).executeQuery(command, mapper)

    fun executeInsert(builder: InsertBuilder): Int =
        CommonSqlClient(configuration).executeInsert(builder)

    fun executeUpdate(builder: UpdateBuilder): Int =
        CommonSqlClient(configuration).executeUpdate(builder)

    fun executeDelete(builder: DeleteBuilder): Int =
        CommonSqlClient(configuration).executeDelete(builder)

    fun executeUpsert(builder: UpsertBuilder): Int =
        CommonSqlClient(configuration).executeUpsert(builder)

    fun select(query: SelectQueryBuilder): List<List<Any?>> =
        CommonSqlClient(configuration).select(query)

    fun <T> transaction(block: (DbConnection) -> T): T {
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException("No DbConnectionProvider is configured")
        return SimpleDbTransactionManager(provider).execute(block)
    }

    interface Builder {

        fun setMicroServiceName(microServiceName: String?): Builder
        fun setMicroServiceExchange(exchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange?): Builder
        fun setDialect(dialect: SqlDialect?): Builder
        fun setDialect(dialect: Dialect?): Builder = setDialect(dialect as SqlDialect?)
        fun setExecutor(executor: DbExecutor?): Builder
        fun setConnectionProvider(provider: DbConnectionProvider?): Builder
        fun setCacheConfig(config: CacheConfig?): Builder
        fun setCacheFactory(factory: org.babyfish.jimmer.sql.cache.CacheFactory?): Builder
        fun setTriggerType(triggerType: TriggerType): Builder
        fun setLogicalDeletedBehavior(behavior: LogicalDeletedBehavior?): Builder
        fun setDefaultBatchSize(size: Int): Builder
        fun setMaxCommandSize(size: Int): Builder
        fun setSqlLoggingEnabled(enabled: Boolean): Builder
        fun setPrettySql(enabled: Boolean): Builder
        fun setOffsetOptimizingThreshold(threshold: Int): Builder
        fun setReverseSortOptimizationEnabled(enabled: Boolean): Builder
        fun setIdGenerator(idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator?): Builder
        fun setIdGenerator(
            entityType: kotlin.reflect.KClass<*>?,
            idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator?
        ): Builder
        fun addDraftInterceptor(interceptor: DraftInterceptor<*, *>?): Builder
        fun addDraftInterceptors(vararg interceptors: DraftInterceptor<*, *>): Builder
        fun addDraftInterceptors(interceptors: Collection<DraftInterceptor<*, *>>): Builder
        fun build(): SqlClient

        companion object {
            const val DEFAULT_BATCH_SIZE = 128
            const val DEFAULT_LIST_BATCH_SIZE = 16
        }
    }

    companion object {
        fun newBuilder(): Builder = NativeSqlClientBuilder()
    }
}

class NativeSqlClientImpl(
    override val configuration: SqlClientConfiguration
) : SqlClient, SqlClientImplementor {

    override val microServiceName: String?
        get() = configuration.microServiceName

    override val dialect: SqlDialect
        get() = configuration.dialect

    internal var attachedKSqlClient: Any? = null
    private val facade: CommonSqlClient = CommonSqlClient(configuration)

    override fun preview(command: SqlCommand): SqlPreviewResult = facade.preview(command)

    override fun executeUpdate(command: SqlCommand): Int = facade.executeUpdate(command)

    override fun <T> executeQueryList(
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): List<T> = facade.executeQueryList(command, mapper)

    override fun <T> executeQuery(
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? = facade.executeQuery(command, mapper)

    override fun executeInsert(builder: InsertBuilder): Int = facade.executeInsert(builder)

    override fun executeUpdate(builder: UpdateBuilder): Int = facade.executeUpdate(builder)

    override fun executeDelete(builder: DeleteBuilder): Int = facade.executeDelete(builder)

    override fun executeUpsert(builder: UpsertBuilder): Int = facade.executeUpsert(builder)

    override fun select(query: SelectQueryBuilder): List<List<Any?>> = facade.select(query)

    override fun <T> transaction(block: (DbConnection) -> T): T {
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException("No DbConnectionProvider is configured")
        return SimpleDbTransactionManager(provider).execute(block)
    }

    private val legacyRuntime: org.babyfish.jimmer.sql.kt.impl.NativeRuntime by lazy {
        org.babyfish.jimmer.sql.kt.impl.NativeRuntime(configuration)
    }

    override fun <E : Any> saveCommand(
        entity: E
    ): org.babyfish.jimmer.sql.ast.mutation.SimpleEntitySaveCommand<E> =
        org.babyfish.jimmer.sql.ast.mutation.NativeLegacySimpleSaveCommand(legacyRuntime, entity)

    override fun <E : Any> saveEntitiesCommand(
        entities: Iterable<E>
    ): org.babyfish.jimmer.sql.ast.mutation.BatchEntitySaveCommand<E> =
        org.babyfish.jimmer.sql.ast.mutation.NativeLegacyBatchSaveCommand(legacyRuntime, entities)
}

class NativeSqlClientBuilder : SqlClient.Builder {

    private val delegate = SqlClientBuilder()

    override fun setMicroServiceName(microServiceName: String?): SqlClient.Builder = apply {
        delegate.microServiceName(microServiceName)
    }

    override fun setMicroServiceExchange(
        exchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange?
    ): SqlClient.Builder = apply {
        delegate.microServiceExchange(exchange)
    }

    override fun setDialect(dialect: SqlDialect?): SqlClient.Builder = apply {
        delegate.dialect(dialect ?: DefaultSqlDialect())
    }

    override fun setDialect(dialect: Dialect?): SqlClient.Builder = setDialect(dialect as SqlDialect?)

    override fun setLogicalDeletedBehavior(
        behavior: LogicalDeletedBehavior?
    ): SqlClient.Builder = apply {
        delegate.logicalDeletedBehavior(behavior)
    }

    override fun setExecutor(executor: DbExecutor?): SqlClient.Builder = apply {
        delegate.executor(executor)
    }

    override fun setConnectionProvider(provider: DbConnectionProvider?): SqlClient.Builder = apply {
        delegate.connectionProvider(provider)
    }

    override fun setCacheConfig(config: CacheConfig?): SqlClient.Builder = apply {
        delegate.cacheConfig(config)
    }

    override fun setCacheFactory(factory: org.babyfish.jimmer.sql.cache.CacheFactory?): SqlClient.Builder =
        apply {
            delegate.cacheFactory(factory)
        }

    override fun setTriggerType(triggerType: TriggerType): SqlClient.Builder = apply {
        delegate.triggerType(triggerType)
    }

    override fun setDefaultBatchSize(size: Int): SqlClient.Builder = apply {
        delegate.defaultBatchSize(size)
    }

    override fun setMaxCommandSize(size: Int): SqlClient.Builder = apply {
        delegate.maxCommandSize(size)
    }

    override fun setSqlLoggingEnabled(enabled: Boolean): SqlClient.Builder = apply {
        delegate.sqlLoggingEnabled(enabled)
    }

    override fun setPrettySql(enabled: Boolean): SqlClient.Builder = apply {
        delegate.prettySql(enabled)
    }

    override fun setOffsetOptimizingThreshold(threshold: Int): SqlClient.Builder = apply {
        delegate.offsetOptimizingThreshold(threshold)
    }

    override fun setReverseSortOptimizationEnabled(enabled: Boolean): SqlClient.Builder = apply {
        delegate.reverseSortOptimizationEnabled(enabled)
    }

    override fun setIdGenerator(
        idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator?
    ): SqlClient.Builder = setIdGenerator(null, idGenerator)

    override fun setIdGenerator(
        entityType: kotlin.reflect.KClass<*>?,
        idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator?
    ): SqlClient.Builder = apply {
        delegate.idGenerator(
            entityType?.let { org.babyfish.jimmer.compat.platformClassOf(it) },
            idGenerator
        )
    }

    override fun addDraftInterceptor(
        interceptor: DraftInterceptor<*, *>?
    ): SqlClient.Builder = apply {
        delegate.addDraftInterceptor(interceptor)
    }

    override fun addDraftInterceptors(
        vararg interceptors: DraftInterceptor<*, *>
    ): SqlClient.Builder = apply {
        delegate.addDraftInterceptors(*interceptors)
    }

    override fun addDraftInterceptors(
        interceptors: Collection<DraftInterceptor<*, *>>
    ): SqlClient.Builder = apply {
        delegate.addDraftInterceptors(interceptors)
    }

    override fun build(): SqlClient = NativeSqlClientImpl(delegate.build())
}

actual typealias SqlClientBuilder = SqlClient.Builder
