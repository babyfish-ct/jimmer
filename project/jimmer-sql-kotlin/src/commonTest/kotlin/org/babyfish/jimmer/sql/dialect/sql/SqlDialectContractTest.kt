package org.babyfish.jimmer.sql.dialect.sql

import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqlDialectContractTest {

    @Test
    fun testDefaultDialectRendering() {
        val dialect = DefaultSqlDialect()
        assertEquals("\"book\"", dialect.quoteIdentifier("book"))
        assertEquals("\"a\"\"b\"", dialect.quoteIdentifier("a\"b"))
        assertEquals("select * from t for update", dialect.forUpdate("select * from t"))
        val paged = dialect.paginate(
            SqlCommand("select * from t where id = ?", listOf(SqlParameter(1, 7L, DbType.LONG))),
            20,
            40
        )
        assertEquals(
            "select * from t where id = ? limit ? offset ?",
            paged.sql
        )
        assertEquals(3, paged.parameters.size)
        assertEquals(20L, paged.parameters[1].value)
        assertEquals(40L, paged.parameters[2].value)
        assertEquals("'O''Reilly'", dialect.stringLiteral("O'Reilly"))
        assertEquals("a || b || c", dialect.concat(listOf("a", "b", "c")))
    }

    @Test
    fun testDialectSpecificPagination() {
        val mysql = MySqlSqlDialect()
        val sql = mysql.paginate(SqlCommand("select 1"), 10, 20)
        assertEquals("select 1 limit ?, ?", sql.sql)
        assertEquals(listOf(20L, 10L), sql.parameters.map { it.value })

        val oracle = OracleSqlDialect()
        val oracleSql = oracle.paginate(SqlCommand("select 1"), 10, 20)
        assertEquals("select 1 offset ? fetch first ? rows only", oracleSql.sql)
        assertEquals(listOf(20L, 10L), oracleSql.parameters.map { it.value })

        val sqlServer = SqlServerSqlDialect()
        val ssSql = sqlServer.paginate(SqlCommand("select 1"), 10, 20)
        assertEquals("select 1 offset ? rows fetch next ? rows only", ssSql.sql)
        assertEquals(listOf(20L, 10L), ssSql.parameters.map { it.value })
    }

    @Test
    fun testDialectCapabilities() {
        assertEquals("h2", H2SqlDialect().name)
        assertEquals(true, H2SqlDialect().supportsUpsert())
        assertEquals(true, SqliteSqlDialect().supportsReturning())
        assertEquals(false, DefaultSqlDialect().supportsUpsert())
        assertEquals("`book`", MySqlSqlDialect().quoteIdentifier("book"))
        assertEquals("tidb", TiDbSqlDialect().name)
        assertEquals(false, MySql5SqlDialect().supportsUpsert())
        assertEquals("mysql5", MySql5SqlDialect().name)
    }
}

class SqlDialectCapabilitiesTest {

    @Test
    fun testExtendedCapabilities() {
        val h2 = H2SqlDialect()
        assertEquals("char(36)", h2.sqlType(DbType.UUID))
        assertEquals("json", h2.sqlType(DbType.JSON))
        assertTrue(h2.isIgnoreCaseLikeSupported())
        assertTrue(h2.isArraySupported())
        assertEquals(" array", h2.arrayTypeSuffix())
        assertEquals("decfloat", h2.rootlessSelectionCastType(DbType.DECIMAL))
        assertEquals("select nextval('seq')", h2.selectIdFromSequenceSql("seq"))
        assertTrue(h2.supportsInsertReturning())
        assertTrue(h2.supportsUpdateReturning())
        assertEquals(" for update nowait", h2.forUpdateSuffix(
            org.babyfish.jimmer.sql.ast.impl.query.ForUpdate(
                org.babyfish.jimmer.sql.ast.query.LockMode.UPDATE,
                org.babyfish.jimmer.sql.ast.query.LockWait.NO_WAIT
            )
        ))

        val pg = PostgreSqlSqlDialect()
        assertEquals("uuid", pg.sqlType(DbType.UUID))
        assertEquals("timestamp with time zone", pg.sqlType(DbType.OFFSET_DATE_TIME))
        assertTrue(pg.supportsUpsertWithNullableKey())
        assertTrue(pg.isTransactionAbortedByError())
        assertEquals("select nextval('seq')", pg.selectIdFromSequenceSql("seq"))
        assertEquals("overriding system value", pg.overrideIdentityIdSql())
        assertEquals(" for update skip locked", pg.forUpdateSuffix(
            org.babyfish.jimmer.sql.ast.impl.query.ForUpdate(
                org.babyfish.jimmer.sql.ast.query.LockMode.UPDATE,
                org.babyfish.jimmer.sql.ast.query.LockWait.SKIP_LOCKED
            )
        ))

        val oracle = OracleSqlDialect()
        assertEquals("varchar2", oracle.sqlType(DbType.STRING))
        assertEquals("number", oracle.sqlType(DbType.INT))
        assertEquals("dual", oracle.constantTableName())
        assertEquals("ROWNUM", oracle.offsetOptimizationNumField())
        assertEquals("select seq.nextval from dual", oracle.selectIdFromSequenceSql("seq"))
        assertEquals(false, oracle.isTupleComparisonSupported())
        assertEquals(false, oracle.isMultiInsertionSupported())

        val sqlServer = SqlServerSqlDialect()
        assertEquals("varchar", sqlServer.sqlType(DbType.STRING))
        assertEquals("datetime", sqlServer.sqlType(DbType.OFFSET_DATE_TIME))
        assertEquals("char(36)", sqlServer.sqlType(DbType.UUID))
        assertTrue(sqlServer.isUpdateAliasRequired())
        assertTrue(sqlServer.isDeletedAliasRequired())
        assertEquals(false, sqlServer.isTupleSupported())
        assertEquals(" with(updlock, rowlock)", sqlServer.forUpdateSuffix(
            org.babyfish.jimmer.sql.ast.impl.query.ForUpdate(
                org.babyfish.jimmer.sql.ast.query.LockMode.UPDATE,
                org.babyfish.jimmer.sql.ast.query.LockWait.DEFAULT
            )
        ))

        val my = MySqlSqlDialect()
        assertEquals("json", my.sqlType(DbType.JSON))
        assertEquals("char(36)", my.sqlType(DbType.UUID))
        assertTrue(my.isIgnoreCaseLikeSupported())
        assertEquals("`id`", my.quoteIdentifier("id"))
        assertEquals(org.babyfish.jimmer.sql.dialect.UpdateJoin.From.UNNECESSARY, my.updateJoin()!!.getFrom())
        assertEquals(org.babyfish.jimmer.sql.dialect.DeleteJoin.From.AS_JOIN, my.deleteJoin()!!.from)

        val sqlite = SqliteSqlDialect()
        assertTrue(sqlite.isDeleteNeedsAsKeyword())
        assertTrue(sqlite.isUpdateNeedsAsKeyword())
        assertEquals(false, sqlite.supportsNoIdUpsert())
        assertTrue(sqlite.isBatchDumb())

        assertEquals(false, TiDbSqlDialect().isForeignKeySupported())
        assertEquals(false, MySql5SqlDialect().supportsUpsert())
        assertEquals(true, MySql5SqlDialect().isExplicitBatchRequired())
    }
}
