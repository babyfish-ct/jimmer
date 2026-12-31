package org.babyfish.jimmer.sql.kt.cfg

import org.babyfish.jimmer.kt.DslScope
import org.babyfish.jimmer.sql.SqlClient
import org.babyfish.jimmer.sql.cache.CacheConfig
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.dialect.sql.SqlDialect
import org.babyfish.jimmer.sql.event.TriggerType

@DslScope
class KSqlClientDsl constructor(
    val javaBuilder: SqlClient.Builder
) {

    fun setMicroServiceName(microServiceName: String?): KSqlClientDsl = apply {
        javaBuilder.setMicroServiceName(microServiceName)
    }

    fun setMicroServiceExchange(
        exchange: org.babyfish.jimmer.sql.runtime.MicroServiceExchange?
    ): KSqlClientDsl = apply {
        javaBuilder.setMicroServiceExchange(exchange)
    }

    fun setDialect(dialect: SqlDialect?): KSqlClientDsl = apply {
        javaBuilder.setDialect(dialect)
    }

    fun setDialect(dialect: Dialect?): KSqlClientDsl = apply {
        javaBuilder.setDialect(dialect)
    }

    fun setExecutor(executor: DbExecutor?): KSqlClientDsl = apply {
        javaBuilder.setExecutor(executor)
    }

    fun setConnectionProvider(provider: DbConnectionProvider?): KSqlClientDsl = apply {
        javaBuilder.setConnectionProvider(provider)
    }

    fun setCacheConfig(config: CacheConfig?): KSqlClientDsl = apply {
        javaBuilder.setCacheConfig(config)
    }

    fun setCacheFactory(factory: org.babyfish.jimmer.sql.cache.CacheFactory): KSqlClientDsl = apply {
        javaBuilder.setCacheFactory(factory)
    }

    fun setTriggerType(triggerType: TriggerType): KSqlClientDsl = apply {
        javaBuilder.setTriggerType(triggerType)
    }

    fun setLogicalDeletedBehavior(
        behavior: org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior?
    ): KSqlClientDsl = apply {
        javaBuilder.setLogicalDeletedBehavior(behavior)
    }

    fun setDefaultBatchSize(size: Int): KSqlClientDsl = apply {
        javaBuilder.setDefaultBatchSize(size)
    }

    fun setMaxCommandSize(size: Int): KSqlClientDsl = apply {
        javaBuilder.setMaxCommandSize(size)
    }

    fun setSqlLoggingEnabled(enabled: Boolean): KSqlClientDsl = apply {
        javaBuilder.setSqlLoggingEnabled(enabled)
    }

    fun setPrettySql(enabled: Boolean): KSqlClientDsl = apply {
        javaBuilder.setPrettySql(enabled)
    }

    fun setOffsetOptimizingThreshold(threshold: Int): KSqlClientDsl = apply {
        javaBuilder.setOffsetOptimizingThreshold(threshold)
    }

    fun setReverseSortOptimizationEnabled(enabled: Boolean): KSqlClientDsl = apply {
        javaBuilder.setReverseSortOptimizationEnabled(enabled)
    }

    fun setIdGenerator(idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator) {
        javaBuilder.setIdGenerator(idGenerator)
    }

    fun setIdGenerator(
        entityType: kotlin.reflect.KClass<*>,
        idGenerator: org.babyfish.jimmer.sql.meta.IdGenerator
    ) {
        javaBuilder.setIdGenerator(entityType, idGenerator)
    }

    fun addDraftInterceptor(interceptor: org.babyfish.jimmer.sql.DraftInterceptor<*, *>) {
        javaBuilder.addDraftInterceptor(interceptor)
    }

    fun addDraftInterceptors(vararg interceptors: org.babyfish.jimmer.sql.DraftInterceptor<*, *>) {
        javaBuilder.addDraftInterceptors(*interceptors)
    }

    fun addDraftInterceptors(
        interceptors: Collection<org.babyfish.jimmer.sql.DraftInterceptor<*, *>>
    ) {
        javaBuilder.addDraftInterceptors(interceptors)
    }

    fun build(): SqlClient = javaBuilder.build()

    fun buildKSqlClient(): org.babyfish.jimmer.sql.kt.KSqlClient {
        val java = javaBuilder.build() as org.babyfish.jimmer.sql.NativeSqlClientImpl
        return org.babyfish.jimmer.sql.kt.impl.NativeKSqlClientImpl(
            java,
            org.babyfish.jimmer.sql.kt.impl.NativeRuntime(java.configuration)
        )
    }
}

fun newKSqlClient(block: KSqlClientDsl.() -> Unit): org.babyfish.jimmer.sql.kt.KSqlClient =
    KSqlClientDsl(SqlClient.newBuilder()).apply(block).buildKSqlClient()
