package org.babyfish.jimmer.sql.dialect.sql

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.dialect.DeleteJoin
import org.babyfish.jimmer.sql.dialect.UpdateJoin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SqlDialectGenerationTest {

    private val base = SqlCommand(
        "select * from t where id = ?",
        listOf(SqlParameter(1, 7L, DbType.LONG))
    )

    private fun values(command: SqlCommand): List<Any?> =
        command.parameters.map { it.value }

    @Test
    fun testDefaultDialectSqlTypesAndRenderMethods() {
        val dialect = DefaultSqlDialect()
        val expectedTypes = mapOf(
            DbType.BOOLEAN to "boolean",
            DbType.BYTE to "tinyint",
            DbType.SHORT to "smallint",
            DbType.INT to "int",
            DbType.LONG to "bigint",
            DbType.FLOAT to "float",
            DbType.DOUBLE to "double",
            DbType.DECIMAL to "decimal",
            DbType.STRING to "varchar",
            DbType.BYTES to "blob",
            DbType.DATE to "date",
            DbType.TIME to "time",
            DbType.TIMESTAMP to "timestamp",
            DbType.DATE_TIME to "datetime",
            DbType.OFFSET_TIME to "time",
            DbType.OFFSET_DATE_TIME to "datetime",
            DbType.ZONED_DATE_TIME to "datetime",
            DbType.UUID to "varchar",
            DbType.JSON to "varchar",
            DbType.OTHER to "varchar"
        )
        for ((type, expected) in expectedTypes) {
            assertEquals(expected, dialect.sqlType(type), "type=$type")
        }
        assertEquals("?", dialect.jdbcParameter())
        assertEquals("?", dialect.jdbcParameter(DbType.LONG))
        assertEquals("true", dialect.booleanLiteral(true))
        assertEquals("false", dialect.booleanLiteral(false))
        assertEquals("'O''Reilly'", dialect.stringLiteral("O'Reilly"))
        assertEquals("a || b || c", dialect.concat(listOf("a", "b", "c")))
        assertEquals("\"", dialect.identifierQuote())
        assertEquals("\"a\"\"b\"", dialect.quoteIdentifier("a\"b"))
    }

    @Test
    fun testDefaultDialectCapabilitiesAndPagination() {
        val dialect = DefaultSqlDialect()
        assertFalse(dialect.supportsUpsert())
        assertFalse(dialect.supportsNoIdUpsert())
        assertFalse(dialect.supportsUpsertWithOptimisticLock())
        assertFalse(dialect.supportsUpsertWithUpdateWhere())
        assertTrue(dialect.supportsUpsertWithMultipleUniqueConstraints())
        assertFalse(dialect.supportsUpsertWithNullableKey())
        assertFalse(dialect.supportsUpsertWithConflictPredicate())
        assertFalse(dialect.supportsUpdateByValuesReturning())
        assertFalse(dialect.supportsUpdateReturning())
        assertFalse(dialect.supportsInsertReturning())
        assertFalse(dialect.supportsUpsertReturning())
        assertFalse(dialect.supportsInsertBatchReturningByOrder())
        assertFalse(dialect.supportsReturning())
        assertTrue(dialect.supportsBatch())
        assertFalse(dialect.isExplicitBatchRequired())
        assertFalse(dialect.isBatchDumb())
        assertFalse(dialect.isIdFetchableByKeyUpdate())
        assertFalse(dialect.isInsertedIdReturningRequired())
        assertFalse(dialect.isTransactionAbortedByError())
        assertFalse(dialect.isBatchUpdateExceptionUnreliable())
        assertFalse(dialect.isIgnoreCaseLikeSupported())
        assertFalse(dialect.isArraySupported())
        assertFalse(dialect.isAnyEqualityOfArraySupported())
        assertTrue(dialect.isTupleSupported())
        assertTrue(dialect.isTupleComparisonSupported())
        assertFalse(dialect.isTupleCountSupported())
        assertTrue(dialect.isMultiInsertionSupported())
        assertTrue(dialect.isForeignKeySupported())
        assertTrue(dialect.isTableOfSubQueryMutable())
        assertFalse(dialect.isDeletedAliasRequired())
        assertFalse(dialect.isDeleteNeedsAsKeyword())
        assertFalse(dialect.isUpdateNeedsAsKeyword())
        assertFalse(dialect.isUpdateAliasRequired())
        assertFalse(dialect.isRootlessSelectionCastRequired())
        assertNull(dialect.rootlessSelectionCastType(DbType.DECIMAL))
        assertEquals("[]", dialect.arrayTypeSuffix())
        assertNull(dialect.getForEachBatchSize())
        assertNull(dialect.offsetOptimizationNumField())
        assertNull(dialect.constantTableName())
        assertNull(dialect.selectIdFromSequenceSql("seq"))
        assertNull(dialect.overrideIdentityIdSql())
        assertEquals(1000, dialect.maxInListSize())
        assertNull(dialect.updateJoin())
        assertNull(dialect.deleteJoin())
        assertEquals(DbType.STRING, dialect.jsonBaseType())

        assertSame(base, dialect.paginate(base, null, null))
        assertEquals("select * from t where id = ? limit ?", dialect.paginate(base, 10, null).sql)
        assertEquals(listOf(7L, 10L), values(dialect.paginate(base, 10, null)))
        assertEquals("select * from t where id = ? offset ?", dialect.paginate(base, null, 5).sql)
        assertEquals(listOf(7L, 5L), values(dialect.paginate(base, null, 5)))
        assertEquals("select * from t where id = ? limit ?", dialect.paginate(base, 10, 0).sql)
        assertEquals(base.sql, dialect.paginate(base, null, 0).sql)
        assertEquals(base.sql, dialect.paginate(base, -1, -1).sql)
        assertEquals("select * from t where id = ? for update", dialect.forUpdate(base.sql))
        assertFailsWith<IllegalArgumentException> {
            dialect.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            dialect.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }
    }

    @Test
    fun testH2DialectGeneration() {
        val dialect = H2SqlDialect()
        assertEquals("h2", dialect.name)
        assertEquals("char(36)", dialect.sqlType(DbType.UUID))
        assertEquals("json", dialect.sqlType(DbType.JSON))
        assertEquals("float(24)", dialect.sqlType(DbType.FLOAT))
        assertEquals("float(53)", dialect.sqlType(DbType.DOUBLE))
        assertEquals("time without time zone", dialect.sqlType(DbType.TIME))
        assertEquals("time", dialect.sqlType(DbType.OFFSET_TIME))
        assertEquals("timestamp", dialect.sqlType(DbType.TIMESTAMP))
        assertEquals("timestamp", dialect.sqlType(DbType.DATE_TIME))
        assertEquals("timestamp with time zone", dialect.sqlType(DbType.OFFSET_DATE_TIME))
        assertEquals("timestamp with time zone", dialect.sqlType(DbType.ZONED_DATE_TIME))
        assertEquals("blob", dialect.sqlType(DbType.BYTES))
        assertEquals("varchar", dialect.sqlType(DbType.STRING))
        assertEquals("varchar", dialect.sqlType(DbType.OTHER))
        assertEquals("int", dialect.sqlType(DbType.INT))
        assertTrue(dialect.supportsUpsert())
        assertTrue(dialect.supportsNoIdUpsert())
        assertTrue(dialect.supportsReturning())
        assertTrue(dialect.isTupleCountSupported())
        assertEquals("decfloat", dialect.rootlessSelectionCastType(DbType.DECIMAL))
        assertEquals("bigint", dialect.rootlessSelectionCastType(DbType.LONG))
        assertEquals("select nextval('seq')", dialect.selectIdFromSequenceSql("seq"))
        assertEquals(" for update", dialect.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertEquals(" for update nowait", dialect.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT)))
        assertEquals(" for update skip locked", dialect.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED)))
        assertEquals(" for share", dialect.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT)))
        assertEquals(" for share nowait", dialect.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)))
        assertFailsWith<IllegalArgumentException> {
            dialect.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            dialect.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(5)))
        }
        assertFailsWith<IllegalArgumentException> {
            ForUpdate(LockMode.SHARE, LockWait.SKIP_LOCKED)
        }
        assertEquals(
            "select * from t where id = ? limit ? offset ?",
            dialect.paginate(base, 10, 20).sql
        )
        assertEquals(listOf(7L, 10L, 20L), values(dialect.paginate(base, 10, 20)))
    }

    @Test
    fun testMySqlFamilyDialectGeneration() {
        val mysql = MySqlSqlDialect()
        assertEquals("mysql", mysql.name)
        assertEquals("`", mysql.identifierQuote())
        assertEquals("`a``b`", mysql.quoteIdentifier("a`b"))
        assertEquals("char(36)", mysql.sqlType(DbType.UUID))
        assertEquals("timestamp", mysql.sqlType(DbType.DATE_TIME))
        assertEquals("timestamp", mysql.sqlType(DbType.OFFSET_DATE_TIME))
        assertEquals("timestamp", mysql.sqlType(DbType.ZONED_DATE_TIME))
        assertEquals("datetime", mysql.sqlType(DbType.OFFSET_TIME))
        assertEquals("json", mysql.sqlType(DbType.JSON))
        assertEquals("varchar", mysql.sqlType(DbType.OTHER))
        assertEquals("tinyint", mysql.sqlType(DbType.BYTE))
        assertTrue(mysql.supportsUpsert())
        assertTrue(mysql.supportsNoIdUpsert())
        assertFalse(mysql.supportsUpsertWithMultipleUniqueConstraints())
        assertEquals(UpdateJoin(true, UpdateJoin.From.UNNECESSARY), mysql.updateJoin())
        assertEquals(DeleteJoin(DeleteJoin.From.AS_JOIN), mysql.deleteJoin())
        assertTrue(mysql.isDeletedAliasRequired())
        assertTrue(mysql.isIdFetchableByKeyUpdate())
        assertFalse(mysql.isTableOfSubQueryMutable())
        assertEquals("select * from t where id = ? limit ?", mysql.paginate(base, 10, null).sql)
        assertEquals(listOf(7L, 10L), values(mysql.paginate(base, 10, null)))
        assertEquals("select * from t where id = ? limit ?, ?", mysql.paginate(base, 10, 20).sql)
        assertEquals(listOf(7L, 20L, 10L), values(mysql.paginate(base, 10, 20)))
        assertEquals(
            "select * from t where id = ? limit ?, ?",
            mysql.paginate(base, null, 20).sql
        )
        assertEquals(listOf(7L, 20L, Long.MAX_VALUE), values(mysql.paginate(base, null, 20)))
        assertEquals("select * from t where id = ? limit ?", mysql.paginate(base, 10, 0).sql)
        assertEquals(base.sql, mysql.paginate(base, null, 0).sql)
        assertEquals(" for update", mysql.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertEquals(" for update nowait", mysql.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT)))
        assertEquals(" for update skip locked", mysql.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED)))
        assertEquals(" for share", mysql.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT)))
        assertEquals(" for share nowait", mysql.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)))
        assertFailsWith<IllegalArgumentException> {
            mysql.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            mysql.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }

        val mysql5 = MySql5SqlDialect()
        assertEquals("mysql5", mysql5.name)
        assertFalse(mysql5.supportsUpsert())
        assertFalse(mysql5.supportsReturning())
        assertEquals(Int.MIN_VALUE, mysql5.getForEachBatchSize())
        assertTrue(mysql5.isExplicitBatchRequired())
        assertTrue(mysql5.isBatchDumb())
        assertFalse(mysql5.isTableOfSubQueryMutable())
        assertTrue(mysql5.isDeletedAliasRequired())
        assertEquals(UpdateJoin(true, UpdateJoin.From.UNNECESSARY), mysql5.updateJoin())
        assertEquals(DeleteJoin(DeleteJoin.From.AS_JOIN), mysql5.deleteJoin())
        assertEquals(" for update", mysql5.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertFailsWith<IllegalArgumentException> {
            mysql5.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            mysql5.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }

        val mariaDb = MariaDbSqlDialect()
        assertEquals("mariadb", mariaDb.name)
        assertTrue(mariaDb.supportsUpsert())
        assertTrue(mariaDb.supportsReturning())
        assertEquals(" for update", mariaDb.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertEquals(" lock in share mode", mariaDb.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT)))
        assertEquals(" for update nowait", mariaDb.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT)))
        assertEquals(" for update skip locked", mariaDb.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED)))
        assertEquals(" lock in share mode nowait", mariaDb.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)))
        assertFailsWith<IllegalArgumentException> {
            mariaDb.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            mariaDb.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }

        val tidb = TiDbSqlDialect()
        assertEquals("tidb", tidb.name)
        assertTrue(tidb.supportsUpsert())
        assertFalse(tidb.isForeignKeySupported())
        assertEquals("`t`", tidb.quoteIdentifier("t"))
    }

    @Test
    fun testPostgresAndSqliteDialectGeneration() {
        val postgres = PostgreSqlSqlDialect()
        assertEquals("postgresql", postgres.name)
        assertEquals("text", postgres.sqlType(DbType.STRING))
        assertEquals("uuid", postgres.sqlType(DbType.UUID))
        assertEquals("numeric", postgres.sqlType(DbType.DECIMAL))
        assertEquals("bytea", postgres.sqlType(DbType.BYTES))
        assertEquals("time with time zone", postgres.sqlType(DbType.OFFSET_TIME))
        assertEquals("timestamp with time zone", postgres.sqlType(DbType.OFFSET_DATE_TIME))
        assertEquals("json", postgres.sqlType(DbType.JSON))
        assertEquals(UpdateJoin(false, UpdateJoin.From.AS_JOIN), postgres.updateJoin())
        assertEquals(DeleteJoin(DeleteJoin.From.AS_USING), postgres.deleteJoin())
        assertEquals("select nextval('seq')", postgres.selectIdFromSequenceSql("seq"))
        assertEquals("overriding system value", postgres.overrideIdentityIdSql())
        assertTrue(postgres.isInsertedIdReturningRequired())
        assertTrue(postgres.isTransactionAbortedByError())
        assertTrue(postgres.isBatchUpdateExceptionUnreliable())
        assertEquals(" for update", postgres.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertEquals(" for share nowait", postgres.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)))
        assertEquals(
            " for no key update skip locked",
            postgres.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.SKIP_LOCKED))
        )
        assertEquals(" for key share", postgres.forUpdateSuffix(ForUpdate(LockMode.PG_KEY_SHARE, LockWait.DEFAULT)))
        assertFailsWith<IllegalArgumentException> {
            postgres.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }
        assertEquals("select * from t where id = ? limit ? offset ?", postgres.paginate(base, 10, 20).sql)

        val sqlite = SqliteSqlDialect()
        assertEquals("sqlite", sqlite.name)
        assertEquals("`", sqlite.identifierQuote())
        assertEquals("`t`", sqlite.quoteIdentifier("t"))
        assertTrue(sqlite.isDeleteNeedsAsKeyword())
        assertTrue(sqlite.isUpdateNeedsAsKeyword())
        assertEquals(UpdateJoin(false, UpdateJoin.From.AS_JOIN), sqlite.updateJoin())
        assertTrue(sqlite.supportsUpsert())
        assertTrue(sqlite.supportsUpsertWithUpdateWhere())
        assertFalse(sqlite.supportsNoIdUpsert())
        assertTrue(sqlite.isBatchDumb())
        assertTrue(sqlite.supportsReturning())
        assertTrue(sqlite.supportsInsertReturning())
        assertFailsWith<IllegalArgumentException> {
            sqlite.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT))
        }
    }

    @Test
    fun testOracleAndSqlServerDialectGeneration() {
        val oracle = OracleSqlDialect()
        assertEquals("oracle", oracle.name)
        assertEquals("varchar2", oracle.sqlType(DbType.STRING))
        assertEquals("number", oracle.sqlType(DbType.DECIMAL))
        assertEquals("binary_float", oracle.sqlType(DbType.FLOAT))
        assertEquals("binary_double", oracle.sqlType(DbType.DOUBLE))
        assertEquals("clob", oracle.sqlType(DbType.JSON))
        assertEquals("select seq.nextval from dual", oracle.selectIdFromSequenceSql("seq"))
        assertEquals("ROWNUM", oracle.offsetOptimizationNumField())
        assertEquals("dual", oracle.constantTableName())
        assertFalse(oracle.isTupleComparisonSupported())
        assertFalse(oracle.isMultiInsertionSupported())
        assertSame(base, oracle.paginate(base, null, null))
        assertEquals("select * from t where id = ? fetch first ? rows only", oracle.paginate(base, 10, null).sql)
        assertEquals(listOf(7L, 10L), values(oracle.paginate(base, 10, null)))
        assertEquals("select * from t where id = ? offset ?", oracle.paginate(base, null, 5).sql)
        assertEquals(listOf(7L, 5L), values(oracle.paginate(base, null, 5)))
        assertEquals("select * from t where id = ? offset ? fetch first ? rows only", oracle.paginate(base, 10, 20).sql)
        assertEquals(listOf(7L, 20L, 10L), values(oracle.paginate(base, 10, 20)))
        assertEquals(" for update", oracle.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)))
        assertEquals(" for update nowait", oracle.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT)))
        assertEquals(" for update skip locked", oracle.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED)))
        assertFailsWith<IllegalArgumentException> {
            oracle.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            oracle.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }

        val sqlServer = SqlServerSqlDialect()
        assertEquals("sqlserver", sqlServer.name)
        assertEquals("varchar", sqlServer.sqlType(DbType.STRING))
        assertEquals("char(36)", sqlServer.sqlType(DbType.UUID))
        assertEquals("real", sqlServer.sqlType(DbType.DOUBLE))
        assertEquals("datetime", sqlServer.sqlType(DbType.OFFSET_DATE_TIME))
        assertEquals("varbinary", sqlServer.sqlType(DbType.BYTES))
        assertFalse(sqlServer.isTupleSupported())
        assertFalse(sqlServer.isTupleComparisonSupported())
        assertTrue(sqlServer.isDeletedAliasRequired())
        assertTrue(sqlServer.isUpdateAliasRequired())
        assertEquals(DeleteJoin(DeleteJoin.From.AS_JOIN), sqlServer.deleteJoin())
        assertSame(base, sqlServer.paginate(base, null, null))
        assertEquals(
            "select * from t where id = ? offset 0 rows fetch next ? rows only",
            sqlServer.paginate(base, 10, null).sql
        )
        assertEquals(listOf(7L, 10L), values(sqlServer.paginate(base, 10, null)))
        assertEquals(
            "select * from t where id = ? offset ? rows",
            sqlServer.paginate(base, null, 5).sql
        )
        assertEquals(listOf(7L, 5L), values(sqlServer.paginate(base, null, 5)))
        assertEquals(
            "select * from t where id = ? offset ? rows fetch next ? rows only",
            sqlServer.paginate(base, 10, 20).sql
        )
        assertEquals(listOf(7L, 20L, 10L), values(sqlServer.paginate(base, 10, 20)))
        assertEquals(
            " with(updlock, rowlock)",
            sqlServer.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT))
        )
        assertEquals(
            " with(updlock, rowlock, readpast)",
            sqlServer.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED))
        )
        assertFailsWith<IllegalArgumentException> {
            sqlServer.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }
        assertFailsWith<IllegalArgumentException> {
            sqlServer.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            sqlServer.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }
    }
}
