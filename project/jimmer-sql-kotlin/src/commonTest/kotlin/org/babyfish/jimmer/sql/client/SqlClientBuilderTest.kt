package org.babyfish.jimmer.sql.client

import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.Draft
import org.babyfish.jimmer.sql.DraftInterceptor
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.dialect.sql.H2SqlDialect
import org.babyfish.jimmer.sql.dialect.sql.MySqlSqlDialect
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.meta.IdGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class SqlClientBuilderTest {

    @Test
    fun testBuilderAndPreviewWithoutDriver() {
        val dialect = MySqlSqlDialect()
        val config = SqlClientBuilder()
            .microServiceName("svc")
            .dialect(dialect)
            .triggerType(TriggerType.BINLOG_ONLY)
            .defaultBatchSize(64)
            .maxCommandSize(1000)
            .sqlLoggingEnabled(true)
            .prettySql(true)
            .build()
        assertEquals("svc", config.microServiceName)
        assertSame(dialect, config.dialect)
        assertEquals(TriggerType.BINLOG_ONLY, config.triggerType)
        assertEquals(64, config.defaultBatchSize)
        assertEquals(1000, config.maxCommandSize)
        val client = CommonSqlClient(config)
        val preview = client.preview(SqlCommand("select id, name from book where id = ?", listOf(
            org.babyfish.jimmer.sql.db.SqlParameter(1, 1L, org.babyfish.jimmer.sql.db.DbType.LONG)
        )))
        assertEquals("select id,\n  name from book where id = 1", preview.formattedSql)
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().defaultBatchSize(0) }
        assertFailsWith<IllegalStateException> { client.executeUpdate(SqlCommand("delete from book")) }
    }

    @Test
    fun testBuilderBoundaries() {
        val config = SqlClientBuilder().dialect(H2SqlDialect()).build()
        assertEquals("h2", config.dialect.name)
        assertEquals(128, config.defaultBatchSize)
        assertFailsWith<IllegalArgumentException> { SqlClientBuilder().maxCommandSize(-1) }
    }

    @Test
    fun testIdGeneratorAndDraftInterceptorConfiguration() {
        val generator = object : IdGenerator {}
        val interceptor = object : DraftInterceptor<Any, Draft> {}
        val stringType = platformClassOf(String::class)
        val config = SqlClientBuilder()
            .idGenerator(null, generator)
            .idGenerator(stringType, generator)
            .addDraftInterceptor(null)
            .addDraftInterceptor(interceptor)
            .addDraftInterceptors(interceptor)
            .build()
        assertSame(generator, config.idGeneratorMap[null])
        assertSame(generator, config.idGeneratorMap[stringType])
        assertEquals(listOf(interceptor, interceptor), config.draftInterceptors)
    }
}
