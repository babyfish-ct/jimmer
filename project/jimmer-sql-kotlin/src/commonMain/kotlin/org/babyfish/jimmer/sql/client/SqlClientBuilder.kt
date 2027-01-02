package org.babyfish.jimmer.sql.client

import org.babyfish.jimmer.sql.ast.expr.DeleteBuilder
import org.babyfish.jimmer.sql.ast.expr.InsertBuilder
import org.babyfish.jimmer.sql.ast.expr.SelectQueryBuilder
import org.babyfish.jimmer.sql.ast.expr.UpdateBuilder
import org.babyfish.jimmer.sql.ast.expr.UpsertBuilder
import org.babyfish.jimmer.sql.cache.CacheConfig
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DefaultDbExecutor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlPreviewResult
import org.babyfish.jimmer.sql.db.SqlFormatter
import org.babyfish.jimmer.sql.dialect.sql.DefaultSqlDialect
import org.babyfish.jimmer.sql.dialect.sql.SqlDialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior

/**
 * Database-independent client configuration and execution facade.
 *
 * Native builds and previews SQL without a driver. A real execution path requires
 * an injected [DbConnectionProvider] and [DbExecutor]; no JDBC types are exposed here.
 */
data class SqlClientConfiguration(
    val microServiceName: String? = null,
    val dialect: SqlDialect = DefaultSqlDialect(),
    val executor: DbExecutor? = null,
    val connectionProvider: DbConnectionProvider? = null,
    val cacheConfig: CacheConfig? = null,
    val cacheFactory: org.babyfish.jimmer.sql.cache.CacheFactory? = null,
    val microServiceExchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange? = null,
    val triggerType: TriggerType = TriggerType.BINLOG_ONLY,
    val logicalDeletedBehavior: LogicalDeletedBehavior = LogicalDeletedBehavior.DEFAULT,
    val defaultBatchSize: Int = 128,
    val maxCommandSize: Int = 0,
    val sqlLoggingEnabled: Boolean = false,
    val prettySql: Boolean = false,
    val offsetOptimizingThreshold: Int = Int.MAX_VALUE,
    val reverseSortOptimizationEnabled: Boolean = false,
    val idGeneratorMap: Map<PlatformClass<*>?, IdGenerator?> = emptyMap(),
    val draftInterceptors: List<DraftInterceptor<*, *>> = emptyList()
)

class SqlClientBuilder {

    private var microServiceName: String? = null
    private var dialect: SqlDialect = DefaultSqlDialect()
    private var executor: DbExecutor? = null
    private var connectionProvider: DbConnectionProvider? = null
    private var cacheConfig: CacheConfig? = null
    private var cacheFactory: org.babyfish.jimmer.sql.cache.CacheFactory? = null
    private var microServiceExchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange? = null
    private var triggerType: TriggerType = TriggerType.BINLOG_ONLY
    private var logicalDeletedBehavior: LogicalDeletedBehavior = LogicalDeletedBehavior.DEFAULT
    private var defaultBatchSize: Int = 128
    private var maxCommandSize: Int = 0
    private var sqlLoggingEnabled: Boolean = false
    private var prettySql: Boolean = false
    private var offsetOptimizingThreshold: Int = Int.MAX_VALUE
    private var reverseSortOptimizationEnabled: Boolean = false
    private val idGeneratorMap = linkedMapOf<PlatformClass<*>?, IdGenerator?>()
    private val draftInterceptors = mutableListOf<DraftInterceptor<*, *>>()

    fun microServiceName(name: String?): SqlClientBuilder = apply { microServiceName = name }
    fun microServiceExchange(exchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange?): SqlClientBuilder = apply {
        microServiceExchange = exchange
    }
    fun dialect(dialect: SqlDialect): SqlClientBuilder = apply { this.dialect = dialect }
    fun executor(executor: DbExecutor?): SqlClientBuilder = apply { this.executor = executor }
    fun connectionProvider(provider: DbConnectionProvider?): SqlClientBuilder = apply { connectionProvider = provider }
    fun cacheConfig(config: CacheConfig?): SqlClientBuilder = apply { cacheConfig = config }
    fun cacheFactory(factory: org.babyfish.jimmer.sql.cache.CacheFactory?): SqlClientBuilder = apply {
        cacheFactory = factory
    }
     fun triggerType(triggerType: TriggerType): SqlClientBuilder = apply { this.triggerType = triggerType }
    fun logicalDeletedBehavior(behavior: LogicalDeletedBehavior?): SqlClientBuilder = apply {
        this.logicalDeletedBehavior = behavior ?: LogicalDeletedBehavior.DEFAULT
    }
    fun defaultBatchSize(size: Int): SqlClientBuilder = apply {
        require(size > 0) { "defaultBatchSize must be positive" }
        defaultBatchSize = size
    }
    fun maxCommandSize(size: Int): SqlClientBuilder = apply {
        require(size >= 0) { "maxCommandSize cannot be negative" }
        maxCommandSize = size
    }
    fun sqlLoggingEnabled(enabled: Boolean): SqlClientBuilder = apply { sqlLoggingEnabled = enabled }
    fun prettySql(enabled: Boolean): SqlClientBuilder = apply { prettySql = enabled }
    fun offsetOptimizingThreshold(threshold: Int): SqlClientBuilder = apply {
        require(threshold >= 0) { "offsetOptimizingThreshold cannot be negative" }
        offsetOptimizingThreshold = threshold
    }
    fun reverseSortOptimizationEnabled(enabled: Boolean): SqlClientBuilder = apply {
        reverseSortOptimizationEnabled = enabled
    }

    fun idGenerator(
        entityType: PlatformClass<*>?,
        idGenerator: IdGenerator?
    ): SqlClientBuilder = apply {
        idGeneratorMap[entityType] = idGenerator
    }

    fun addDraftInterceptor(interceptor: DraftInterceptor<*, *>?): SqlClientBuilder = apply {
        if (interceptor != null) draftInterceptors.add(interceptor)
    }

    fun addDraftInterceptors(vararg interceptors: DraftInterceptor<*, *>): SqlClientBuilder =
        addDraftInterceptors(interceptors.asList())

    fun addDraftInterceptors(interceptors: Collection<DraftInterceptor<*, *>>): SqlClientBuilder = apply {
        draftInterceptors.addAll(interceptors)
    }

    fun build(): SqlClientConfiguration = SqlClientConfiguration(
        microServiceName = microServiceName,
        dialect = dialect,
        executor = executor,
        connectionProvider = connectionProvider,
        cacheConfig = cacheConfig,
        cacheFactory = cacheFactory,
        microServiceExchange = microServiceExchange,
        triggerType = triggerType,
        logicalDeletedBehavior = logicalDeletedBehavior,
        defaultBatchSize = defaultBatchSize,
        maxCommandSize = maxCommandSize,
        sqlLoggingEnabled = sqlLoggingEnabled,
        prettySql = prettySql,
        offsetOptimizingThreshold = offsetOptimizingThreshold,
        reverseSortOptimizationEnabled = reverseSortOptimizationEnabled,
        idGeneratorMap = idGeneratorMap.toMap(),
        draftInterceptors = draftInterceptors.toList()
    )
}

class CommonSqlClient(
    val configuration: SqlClientConfiguration
) {
    val dialect: SqlDialect
        get() = configuration.dialect

    fun preview(command: SqlCommand): SqlPreviewResult {
        val formatted = if (configuration.prettySql) {
            SqlFormatter.formatPretty(command)
        } else {
            SqlFormatter.format(command)
        }
        return SqlPreviewResult(command, formatted)
    }

    fun executeUpdate(command: SqlCommand): Int {
        val executor = configuration.executor
            ?: throw IllegalStateException("No DbExecutor is configured")
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException("No DbConnectionProvider is configured")
        val connection: DbConnection = provider.openConnection()
        try {
            return executor.executeUpdate(connection, command)
        } finally {
            connection.close()
        }
    }

    fun <T> executeQueryList(
        command: SqlCommand,
        mapper: (org.babyfish.jimmer.sql.db.DbResultSet) -> T
    ): List<T> {
        val executor = configuration.executor
            ?: throw IllegalStateException("No DbExecutor is configured")
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException("No DbConnectionProvider is configured")
        val connection = provider.openConnection()
        try {
            val rows = mutableListOf<T>()
            executor.forEachQuery(connection, command) { rs -> rows += mapper(rs) }
            return rows
        } finally {
            connection.close()
        }
    }

    fun executeInsert(builder: InsertBuilder): Int =
        executeUpdate(builder.build())

    fun executeUpdate(builder: UpdateBuilder): Int =
        executeUpdate(builder.build())

    fun executeDelete(builder: DeleteBuilder): Int =
        executeUpdate(builder.build())

    fun executeUpsert(builder: UpsertBuilder): Int =
        executeUpdate(builder.build())

    fun select(query: SelectQueryBuilder): List<List<Any?>> {
        val command = query.build()
        return executeQueryList(command) { resultSet ->
            val metadata = resultSet.getMetaData()
            val row = ArrayList<Any?>(metadata.getColumnCount())
            for (index in 1..metadata.getColumnCount()) {
                row.add(resultSet.get(index))
            }
            row
        }
    }

    fun <T> executeQuery(command: SqlCommand, mapper: (org.babyfish.jimmer.sql.db.DbResultSet) -> T): T? {
        val executor = configuration.executor
            ?: throw IllegalStateException("No DbExecutor is configured")
        val provider = configuration.connectionProvider
            ?: throw IllegalStateException("No DbConnectionProvider is configured")
        val connection = provider.openConnection()
        try {
            return executor.executeQuery(connection, command, mapper)
        } finally {
            connection.close()
        }
    }
}
