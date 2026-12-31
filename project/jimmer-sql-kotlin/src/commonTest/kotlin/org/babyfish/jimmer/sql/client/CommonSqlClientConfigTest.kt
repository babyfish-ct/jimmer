package org.babyfish.jimmer.sql.client

import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.cache.CacheConfig
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbConnectionProvider
import org.babyfish.jimmer.sql.db.DbExecutor
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.dialect.sql.DefaultSqlDialect
import org.babyfish.jimmer.sql.dialect.sql.H2SqlDialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.MicroServiceExchange as Exchange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private object DummyExchange : Exchange {
    override fun findByIds(
        microServiceName: String,
        ids: Collection<*>,
        fetcher: org.babyfish.jimmer.sql.fetcher.Fetcher<*>
    ): List<org.babyfish.jimmer.runtime.ImmutableSpi> = emptyList()

    override fun findByAssociatedIds(
        microServiceName: String,
        prop: org.babyfish.jimmer.meta.ImmutableProp,
        targetIds: Collection<*>,
        fetcher: org.babyfish.jimmer.sql.fetcher.Fetcher<*>
    ): List<org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, org.babyfish.jimmer.runtime.ImmutableSpi>> = emptyList()
}

private object DummyExecutor : DbExecutor {
    var updates = mutableListOf<SqlCommand>()
    override fun <T> executeQuery(
        connection: DbConnection,
        command: SqlCommand,
        mapper: (DbResultSet) -> T
    ): T? = null

    override fun executeUpdate(connection: DbConnection, command: SqlCommand): Int {
        updates += command
        return 1
    }

    override fun forEachQuery(
        connection: DbConnection,
        command: SqlCommand,
        consumer: (DbResultSet) -> Unit
    ): Int = 0
}

class CommonSqlClientConfigTest {

    @Test
    fun testBuilderDefaults() {
        val c = SqlClientBuilder().build()
        assertNull(c.microServiceName)
        assertEquals(DefaultSqlDialect().name, c.dialect.name)
        assertNull(c.executor)
        assertNull(c.connectionProvider)
        assertNull(c.cacheConfig)
        assertNull(c.cacheFactory)
        assertNull(c.microServiceExchange)
        assertEquals(TriggerType.BINLOG_ONLY, c.triggerType)
        assertEquals(LogicalDeletedBehavior.DEFAULT, c.logicalDeletedBehavior)
        assertEquals(128, c.defaultBatchSize)
        assertEquals(0, c.maxCommandSize)
        assertFalse(c.sqlLoggingEnabled)
        assertFalse(c.prettySql)
        assertEquals(Int.MAX_VALUE, c.offsetOptimizingThreshold)
        assertFalse(c.reverseSortOptimizationEnabled)
        assertTrue(c.idGeneratorMap.isEmpty())
        assertTrue(c.draftInterceptors.isEmpty())
    }

    @Test
    fun testBuilderMicroServiceAndDialect() {
        val c = SqlClientBuilder()
            .microServiceName("order-service")
            .microServiceExchange(DummyExchange)
            .dialect(H2SqlDialect())
            .build()
        assertEquals("order-service", c.microServiceName)
        assertSame(DummyExchange, c.microServiceExchange)
        assertEquals("h2", c.dialect.name)
        assertTrue(c.dialect is H2SqlDialect)
    }

    @Test
    fun testBuilderExecutorProviderAndCache() {
        val executor = DummyExecutor
        val provider = DbConnectionProvider { throw UnsupportedOperationException() }
        val cacheConfig = CacheConfig()
        val cacheFactory = object : org.babyfish.jimmer.sql.cache.CacheFactory {}
        val c = SqlClientBuilder()
            .executor(executor)
            .connectionProvider(provider)
            .cacheConfig(cacheConfig)
            .cacheFactory(cacheFactory)
            .build()
        assertSame(executor, c.executor)
        assertSame(provider, c.connectionProvider)
        assertSame(cacheConfig, c.cacheConfig)
        assertSame(cacheFactory, c.cacheFactory)
    }

    @Test
    fun testBuilderTriggerTypes() {
        for (type in TriggerType.entries) {
            assertEquals(
                type,
                SqlClientBuilder().triggerType(type).build().triggerType
            )
        }
    }

    @Test
    fun testBuilderLogicalDeletedBehavior() {
        assertEquals(
            LogicalDeletedBehavior.IGNORED,
            SqlClientBuilder().logicalDeletedBehavior(LogicalDeletedBehavior.IGNORED).build().logicalDeletedBehavior
        )
        assertEquals(
            LogicalDeletedBehavior.DEFAULT,
            SqlClientBuilder().logicalDeletedBehavior(null).build().logicalDeletedBehavior
        )
    }

    @Test
    fun testBuilderBatchAndCommandSizes() {
        val c = SqlClientBuilder()
            .defaultBatchSize(32)
            .maxCommandSize(100)
            .build()
        assertEquals(32, c.defaultBatchSize)
        assertEquals(100, c.maxCommandSize)
        assertEquals(0, SqlClientBuilder().maxCommandSize(0).build().maxCommandSize)
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().defaultBatchSize(0) }
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().defaultBatchSize(-1) }
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().maxCommandSize(-1) }
    }

    @Test
    fun testBuilderLoggingPrettyAndOptimizationOptions() {
        val c = SqlClientBuilder()
            .sqlLoggingEnabled(true)
            .prettySql(true)
            .offsetOptimizingThreshold(50)
            .reverseSortOptimizationEnabled(true)
            .build()
        assertTrue(c.sqlLoggingEnabled)
        assertTrue(c.prettySql)
        assertEquals(50, c.offsetOptimizingThreshold)
        assertTrue(c.reverseSortOptimizationEnabled)
        assertEquals(0, SqlClientBuilder().offsetOptimizingThreshold(0).build().offsetOptimizingThreshold)
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().offsetOptimizingThreshold(-1) }
    }

    @Test
    fun testBuilderIdGenerators() {
        val generator = object : IdGenerator {}
        val stringType = platformClassOf(String::class)
        val c = SqlClientBuilder()
            .idGenerator(null, generator)
            .idGenerator(stringType, generator)
            .build()
        assertSame(generator, c.idGeneratorMap[null])
        assertSame(generator, c.idGeneratorMap[stringType])
        val nullGenerator = SqlClientBuilder().idGenerator(null, null).build()
        assertTrue(nullGenerator.idGeneratorMap.containsKey(null))
        assertNull(nullGenerator.idGeneratorMap[null])
    }

    @Test
    fun testBuilderDraftInterceptors() {
        val i1 = object : DraftInterceptor<Any, Draft> {}
        val i2 = object : DraftInterceptor<Any, Draft> {}
        val i3 = object : DraftInterceptor<Any, Draft> {}
        val c = SqlClientBuilder()
            .addDraftInterceptor(i1)
            .addDraftInterceptor(null)
            .addDraftInterceptors(i2, i3)
            .addDraftInterceptors(emptyList())
            .build()
        assertEquals(listOf(i1, i2, i3), c.draftInterceptors)
        val c2 = SqlClientBuilder().addDraftInterceptors(listOf(i2, i1)).build()
        assertEquals(listOf(i2, i1), c2.draftInterceptors)
    }

    @Test
    fun testConfigurationDataClassCopyAndEquality() {
        val original = SqlClientBuilder().microServiceName("svc").prettySql(true).build()
        assertEquals(original, original.copy())
        assertEquals(original.hashCode(), original.copy().hashCode())
        assertFalse(original.equals(original.copy(microServiceName = "other")))
        val modified = original.copy(defaultBatchSize = 10, sqlLoggingEnabled = true)
        assertEquals("svc", modified.microServiceName)
        assertEquals(10, modified.defaultBatchSize)
        assertTrue(modified.sqlLoggingEnabled)
    }

    @Test
    fun testCommonSqlClientPreviewPlainAndPretty() {
        val config = SqlClientBuilder().build()
        val client = CommonSqlClient(config)
        assertEquals(DefaultSqlDialect().name, client.dialect.name)
        val command = SqlCommand(
            "select a, b from t where id = ? and name = ?",
            listOf(SqlParameter(1, 1L), SqlParameter(2, "x"))
        )
        val plain = client.preview(command)
        assertEquals("select a, b from t where id = 1 and name = 'x'", plain.formattedSql)
        assertSame(command, plain.command)
        val prettyConfig = SqlClientBuilder().prettySql(true).build()
        val pretty = CommonSqlClient(prettyConfig).preview(command)
        assertEquals("select a,\n  b from t where id = 1 and name = 'x'", pretty.formattedSql)
    }

    @Test
    fun testCommonSqlClientExecutionRequiresExecutorAndProvider() {
        val client = CommonSqlClient(SqlClientBuilder().build())
        val command = SqlCommand("delete from t")
        val noExecutor = assertFailsWith<IllegalStateException> { client.executeUpdate(command) }
        assertTrue(noExecutor.message!!.contains("No DbExecutor"))
        assertFailsWith<IllegalStateException> { client.executeQuery(command) { it.get(1) } }
        assertFailsWith<IllegalStateException> { client.executeQueryList(command) { it.get(1) } }

        val withExecutor = CommonSqlClient(SqlClientBuilder().executor(DummyExecutor).build())
        val noProvider = assertFailsWith<IllegalStateException> { withExecutor.executeUpdate(command) }
        assertTrue(noProvider.message!!.contains("No DbConnectionProvider"))
    }

    @Test
    fun testCommonSqlClientBuilderDoesNotExposeDriverConfiguration() {
        val config = SqlClientBuilder().build()
        assertNull(config.executor)
        assertNull(config.connectionProvider)
        assertNotNull(config.dialect)
    }

    @Test
    fun testSqlClientBuilderMicroServiceExchangeNull() {
        val config = SqlClientBuilder().microServiceExchange(null).build()
        assertNull(config.microServiceExchange)
        val config2 = SqlClientBuilder().microServiceExchange(null as Exchange?).build()
        assertNull(config2.microServiceExchange)
        val config3 = SqlClientBuilder().microServiceName(null).build()
        assertNull(config3.microServiceName)
    }
}
