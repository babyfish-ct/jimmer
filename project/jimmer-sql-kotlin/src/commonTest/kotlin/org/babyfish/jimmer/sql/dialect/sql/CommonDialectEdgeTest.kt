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

private val baseCommand = SqlCommand(
    "select id from t where id = ?",
    listOf(SqlParameter(1, 7L, DbType.LONG))
)

class CommonDialectEdgeTest {

    @Test
    fun testDefaultDialectRemainingFlags() {
        val d = DefaultSqlDialect()
        assertEquals("default", d.name)
        assertFalse(d.isArraySupported())
        assertFalse(d.isAnyEqualityOfArraySupported())
        assertTrue(d.isTupleSupported())
        assertTrue(d.isTupleComparisonSupported())
        assertFalse(d.isTupleCountSupported())
        assertTrue(d.isMultiInsertionSupported())
        assertTrue(d.isForeignKeySupported())
        assertTrue(d.isTableOfSubQueryMutable())
        assertFalse(d.isDeletedAliasRequired())
        assertFalse(d.isDeleteNeedsAsKeyword())
        assertFalse(d.isUpdateNeedsAsKeyword())
        assertFalse(d.isUpdateAliasRequired())
        assertFalse(d.isRootlessSelectionCastRequired())
        assertNull(d.rootlessSelectionCastType(DbType.LONG))
        assertEquals("[]", d.arrayTypeSuffix())
        assertNull(d.getForEachBatchSize())
        assertNull(d.offsetOptimizationNumField())
        assertNull(d.constantTableName())
        assertNull(d.selectIdFromSequenceSql("seq"))
        assertNull(d.overrideIdentityIdSql())
        assertEquals(1000, d.maxInListSize())
        assertNull(d.updateJoin())
        assertNull(d.deleteJoin())
        assertEquals(DbType.STRING, d.jsonBaseType())
        assertTrue(d.supportsBatch())
        assertFalse(d.isExplicitBatchRequired())
        assertFalse(d.isBatchDumb())
        assertFalse(d.isIdFetchableByKeyUpdate())
        assertFalse(d.isInsertedIdReturningRequired())
        assertFalse(d.isTransactionAbortedByError())
        assertFalse(d.isBatchUpdateExceptionUnreliable())
        assertFalse(d.isIgnoreCaseLikeSupported())
    }

    @Test
    fun testDefaultDialectReturningAndPaginationOverloads() {
        val d = DefaultSqlDialect()
        assertFalse(d.supportsReturning())
        assertEquals("a || b", d.concat(listOf("a", "b")))
        assertEquals("", d.concat(emptyList()))
        assertEquals("a", d.concat(listOf("a")))
        val limitInt = d.paginate(baseCommand, 10, null)
        assertEquals("select id from t where id = ? limit ?", limitInt.sql)
        assertEquals(listOf(7L, 10L), limitInt.parameters.map { it.value })
        val offsetOnly = d.paginate(baseCommand, null, 5L)
        assertEquals("select id from t where id = ? offset ?", offsetOnly.sql)
        assertEquals(listOf(7L, 5L), offsetOnly.parameters.map { it.value })
        assertSame(baseCommand, d.paginate(baseCommand, null, null))
    }

    @Test
    fun testDefaultDialectForUpdateErrorsAndIdentifier() {
        val d = DefaultSqlDialect()
        assertEquals("\"a\"\"b\"", d.quoteIdentifier("a\"b"))
        assertEquals("select 1 for update", d.forUpdate("select 1"))
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }
    }

    @Test
    fun testH2ExtraCapabilitiesAndErrors() {
        val d = H2SqlDialect()
        assertEquals("h2", d.name)
        assertEquals("\"x\"", d.quoteIdentifier("x"))
        assertEquals("decfloat", d.rootlessSelectionCastType(DbType.DECIMAL))
        assertEquals("bigint", d.rootlessSelectionCastType(DbType.LONG))
        assertEquals("select nextval('seq')", d.selectIdFromSequenceSql("seq"))
        assertEquals("select id from t where id = ? limit ?", d.paginate(baseCommand, 2, null).sql)
        assertNull(d.updateJoin())
        assertNull(d.deleteJoin())
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.SKIP_LOCKED))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(2)))
        }
        assertTrue(d.isArraySupported())
        assertEquals(" array", d.arrayTypeSuffix())
    }

    @Test
    fun testMySqlExtraCapabilitiesAndErrors() {
        val d = MySqlSqlDialect()
        assertEquals("mysql", d.name)
        assertEquals("`x`", d.quoteIdentifier("x"))
        assertEquals("`a``b`", d.quoteIdentifier("a`b"))
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.SKIP_LOCKED))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(1)))
        }
        assertTrue(d.isIgnoreCaseLikeSupported())
        assertTrue(d.isIdFetchableByKeyUpdate())
        assertFalse(d.isTableOfSubQueryMutable())
        assertTrue(d.isDeletedAliasRequired())
        assertFalse(d.supportsUpsertWithMultipleUniqueConstraints())
        assertEquals(UpdateJoin.From.UNNECESSARY, d.updateJoin()!!.getFrom())
        assertTrue(d.updateJoin()!!.isJoinedTableUpdatable())
        assertEquals(DeleteJoin.From.AS_JOIN, d.deleteJoin()!!.from)
    }

    @Test
    fun testMySqlPaginationEdgeCases() {
        val d = MySqlSqlDialect()
        assertEquals("select id from t where id = ? limit ?", d.paginate(baseCommand, 5, 0).sql)
        val noLimit = d.paginate(baseCommand, null, 10)
        assertEquals(listOf(7L, 10L, Long.MAX_VALUE), noLimit.parameters.map { it.value })
        assertEquals(baseCommand.sql, d.paginate(baseCommand, null, 0).sql)
        assertEquals(baseCommand.sql, d.paginate(baseCommand, null, null).sql)
        assertEquals(
            "select id from t where id = ? limit ?, ?",
            d.paginate(baseCommand, 10L, 20L).sql
        )
    }

    @Test
    fun testMySql5AndMariaDbExtra() {
        val mysql5 = MySql5SqlDialect()
        val maria = MariaDbSqlDialect()
        assertEquals("mysql5", mysql5.name)
        assertEquals("mariadb", maria.name)
        assertFalse(mysql5.supportsUpsert())
        assertFalse(mysql5.supportsReturning())
        assertEquals(Int.MIN_VALUE, mysql5.getForEachBatchSize())
        assertTrue(mysql5.isExplicitBatchRequired())
        assertTrue(mysql5.isBatchDumb())
        assertFalse(mysql5.isTableOfSubQueryMutable())
        assertTrue(mysql5.isDeletedAliasRequired())
        assertTrue(maria.supportsUpsert())
        assertTrue(maria.supportsReturning())
        assertEquals(" lock in share mode", maria.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT)))
        assertEquals(" lock in share mode nowait", maria.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)))
        assertEquals(" for update skip locked", maria.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED)))
        assertFailsWith<IllegalArgumentException> {
            maria.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(2)))
        }
        assertFailsWith<IllegalArgumentException> {
            mysql5.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            mysql5.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }
        val tidb = TiDbSqlDialect()
        assertEquals("tidb", tidb.name)
        assertFalse(tidb.isForeignKeySupported())
        assertTrue(tidb.supportsUpsert())
    }

    @Test
    fun testPostgresExtra() {
        val d = PostgreSqlSqlDialect()
        assertEquals("postgresql", d.name)
        assertEquals("overriding system value", d.overrideIdentityIdSql())
        assertTrue(d.isArraySupported())
        assertEquals("[]", d.arrayTypeSuffix())
        assertTrue(d.isInsertedIdReturningRequired())
        assertTrue(d.isTransactionAbortedByError())
        assertTrue(d.isBatchUpdateExceptionUnreliable())
        assertTrue(d.supportsUpsertWithOptimisticLock())
        assertTrue(d.supportsUpsertWithNullableKey())
        assertTrue(d.supportsInsertBatchReturningByOrder())
        assertEquals(" for no key update", d.forUpdateSuffix(ForUpdate(LockMode.PG_NO_KEY_UPDATE, LockWait.DEFAULT)))
        assertEquals(" for key share nowait", d.forUpdateSuffix(ForUpdate(LockMode.PG_KEY_SHARE, LockWait.NO_WAIT)))
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(3)))
        }
        assertEquals("select nextval('seq')", d.selectIdFromSequenceSql("seq"))
        assertEquals(UpdateJoin.From.AS_JOIN, d.updateJoin()!!.getFrom())
        assertEquals(DeleteJoin.From.AS_USING, d.deleteJoin()!!.from)
    }

    @Test
    fun testSqliteExtra() {
        val d = SqliteSqlDialect()
        assertEquals("sqlite", d.name)
        assertEquals("`a``b`", d.quoteIdentifier("a`b"))
        assertTrue(d.isDeleteNeedsAsKeyword())
        assertTrue(d.isUpdateNeedsAsKeyword())
        assertEquals(UpdateJoin.From.AS_JOIN, d.updateJoin()!!.getFrom())
        assertFalse(d.updateJoin()!!.isJoinedTableUpdatable())
        assertTrue(d.supportsUpsert())
        assertFalse(d.supportsNoIdUpsert())
        assertTrue(d.supportsUpsertWithUpdateWhere())
        assertTrue(d.isBatchDumb())
        assertTrue(d.supportsReturning())
        assertTrue(d.supportsInsertReturning())
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.DEFAULT))
        }
    }

    @Test
    fun testOracleExtra() {
        val d = OracleSqlDialect()
        assertEquals("oracle", d.name)
        assertEquals("select seq.nextval from dual", d.selectIdFromSequenceSql("seq"))
        assertEquals("ROWNUM", d.offsetOptimizationNumField())
        assertEquals("dual", d.constantTableName())
        assertFalse(d.isTupleComparisonSupported())
        assertFalse(d.isMultiInsertionSupported())
        assertSame(baseCommand, d.paginate(baseCommand, null, null))
        assertEquals("select id from t where id = ?", d.paginate(baseCommand, null, 0).sql)
        assertEquals("select id from t where id = ? fetch first ? rows only", d.paginate(baseCommand, 1, null).sql)
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(1)))
        }
    }

    @Test
    fun testSqlServerExtra() {
        val d = SqlServerSqlDialect()
        assertEquals("sqlserver", d.name)
        assertEquals(
            "select 1 offset 0 rows fetch next ? rows only",
            d.paginate(SqlCommand("select 1"), 10L, null).sql
        )
        assertFalse(d.isTupleSupported())
        assertFalse(d.isTupleComparisonSupported())
        assertTrue(d.isDeletedAliasRequired())
        assertTrue(d.isUpdateAliasRequired())
        assertEquals(DeleteJoin.From.AS_JOIN, d.deleteJoin()!!.from)
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        }
        assertFailsWith<IllegalArgumentException> {
            d.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.seconds(1)))
        }
        assertSame(baseCommand, d.paginate(baseCommand, null, null))
    }

    @Test
    fun testSqlTypeAvailabilityForAllDialects() {
        val dialects: List<SqlDialect> = listOf(
            DefaultSqlDialect(),
            H2SqlDialect(),
            MySqlSqlDialect(),
            MySql5SqlDialect(),
            MariaDbSqlDialect(),
            PostgreSqlSqlDialect(),
            SqliteSqlDialect(),
            OracleSqlDialect(),
            SqlServerSqlDialect(),
            TiDbSqlDialect()
        )
        for (dialect in dialects) {
            assertTrue(dialect.name.isNotEmpty())
            for (type in DbType.entries) {
                assertTrue(dialect.sqlType(type).isNotEmpty(), "${dialect.name}:$type")
            }
            assertEquals("?", dialect.jdbcParameter(type = DbType.LONG))
            assertEquals("'a''b'", dialect.stringLiteral("a'b"))
            assertEquals("false", dialect.booleanLiteral(false))
        }
    }

    @Test
    fun testDefaultDialectPaginationAndForUpdateResult() {
        val d = DefaultSqlDialect()
        val command = d.paginate(baseCommand, 10L, 20L)
        assertEquals("select id from t where id = ? limit ? offset ?", command.sql)
        assertEquals(listOf(7L, 10L, 20L), command.parameters.map { it.value })
        assertEquals("select 1 for update", d.forUpdate("select 1"))
        assertEquals("select 1", d.forUpdate("select 1", ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)).substringBefore(" for update"))
    }

    @Test
    fun testSqliteQuotedIdentifierAndDefaultPagination() {
        val d = SqliteSqlDialect()
        assertEquals("`table`", d.quoteIdentifier("table"))
        val command = d.paginate(baseCommand, 10L, 5L)
        assertEquals("select id from t where id = ? limit ? offset ?", command.sql)
        assertEquals(listOf(7L, 10L, 5L), command.parameters.map { it.value })
    }
}
