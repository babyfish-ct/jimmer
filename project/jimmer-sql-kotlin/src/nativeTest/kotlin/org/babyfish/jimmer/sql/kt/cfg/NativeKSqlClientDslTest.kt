package org.babyfish.jimmer.sql.kt.cfg

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.babyfish.jimmer.sql.SqlClient

class NativeKSqlClientDslTest {
    @Test
    fun testCustomizerAdapter() {
        val builder = SqlClient.newBuilder()
        val customizer = KCustomizer { dsl ->
            dsl.setMicroServiceName("customized")
            dsl.setDefaultBatchSize(64)
        }.toJavaCustomizer()
        customizer.customize(builder)
        val client = builder.build()
        assertEquals("customized", client.microServiceName)
        assertEquals(64, client.configuration.defaultBatchSize)
    }

    @Test
    fun testBuildConfiguredClient() {
        val client = KSqlClientDsl(SqlClient.newBuilder())
            .setMicroServiceName("svc")
            .setDefaultBatchSize(42)
            .setMaxCommandSize(7)
            .setSqlLoggingEnabled(true)
            .setPrettySql(true)
            .build()
        assertEquals("svc", client.microServiceName)
        val config = client.configuration
        assertEquals(42, config.defaultBatchSize)
        assertEquals(7, config.maxCommandSize)
        assertTrue(config.sqlLoggingEnabled)
        assertTrue(config.prettySql)
    }
}
