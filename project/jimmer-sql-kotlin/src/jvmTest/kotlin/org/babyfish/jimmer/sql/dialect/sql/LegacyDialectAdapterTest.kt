package org.babyfish.jimmer.sql.dialect.sql

import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.dialect.H2Dialect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LegacyDialectAdapterTest {

    @Test
    fun testAdapterCapabilitiesAndTypes() {
        val adapter = LegacyDialectAdapter(H2Dialect())
        assertEquals("h2", adapter.name)
        assertTrue(adapter.supportsUpsert())
        assertTrue(adapter.supportsBatch())
        assertTrue(adapter.sqlType(DbType.LONG).isNotEmpty())
        assertTrue(adapter.sqlType(DbType.STRING).contains("varchar"))
    }

    @Test
    fun testPaginationDelegation() {
        val command = org.babyfish.jimmer.sql.db.SqlCommand(
            "select * from t where id = ?",
            listOf(org.babyfish.jimmer.sql.db.SqlParameter(1, 1L, DbType.LONG))
        )
        val paged = LegacyDialectAdapter(H2Dialect()).paginate(command, 10, 20)
        assertEquals("select * from t where id = ? limit ? offset ?", paged.sql)
        assertEquals(listOf(1L, 10L, 20L), paged.parameters.map { (it.value as Number).toLong() })
    }


    @Test
    fun testForUpdateDelegation() {
        val pg = LegacyDialectAdapter(org.babyfish.jimmer.sql.dialect.PostgresDialect())
        val suffix = pg.forUpdateSuffix(
            org.babyfish.jimmer.sql.ast.impl.query.ForUpdate(
                org.babyfish.jimmer.sql.ast.query.LockMode.SHARE,
                org.babyfish.jimmer.sql.ast.query.LockWait.NO_WAIT
            )
        )
        assertEquals(" for share nowait", suffix)
        val h2 = LegacyDialectAdapter(H2Dialect())
        assertEquals(" for update", h2.forUpdateSuffix(
            org.babyfish.jimmer.sql.ast.impl.query.ForUpdate(
                org.babyfish.jimmer.sql.ast.query.LockMode.UPDATE,
                org.babyfish.jimmer.sql.ast.query.LockWait.DEFAULT
            )
        ))
    }

}
