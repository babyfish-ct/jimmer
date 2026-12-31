package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeDialectGenerationTest {

    private val command = SqlCommand(
        "select * from t where id = ?",
        listOf(SqlParameter(1, 1L, DbType.LONG))
    )

    @Test
    fun testNativeDialectFacadesGenerateSql() {
        assertEquals("default", DefaultDialect().name)
        assertEquals("\"t\"", DefaultDialect().quoteIdentifier("t"))
        assertEquals(
            "select * from t where id = ? limit ?",
            DefaultDialect().paginate(command, 10, null).sql
        )

        val h2 = H2Dialect()
        assertEquals("h2", h2.name)
        assertEquals("char(36)", h2.sqlType(DbType.UUID))
        assertTrue(h2.supportsUpsert())
        assertEquals(
            " for update nowait",
            h2.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.NO_WAIT))
        )

        val mysql = MySqlDialect()
        assertEquals("mysql", mysql.name)
        assertEquals("`t`", mysql.quoteIdentifier("t"))
        assertTrue(mysql.supportsUpsert())
        assertEquals(
            "select * from t where id = ? limit ?, ?",
            mysql.paginate(command, 10, 20).sql
        )
        assertEquals(UpdateJoin.From.UNNECESSARY, mysql.updateJoin()!!.getFrom())
        assertEquals(DeleteJoin.From.AS_JOIN, mysql.deleteJoin()!!.from)

        val mysql5 = MySql5Dialect()
        assertEquals("mysql5", mysql5.name)
        assertFalse(mysql5.supportsUpsert())
        assertEquals(Int.MIN_VALUE, mysql5.getForEachBatchSize())

        val mariaDb = MariaDbDialect()
        assertEquals("mariadb", mariaDb.name)
        assertTrue(mariaDb.supportsReturning())
        assertEquals(
            " lock in share mode",
            mariaDb.forUpdateSuffix(ForUpdate(LockMode.SHARE, LockWait.DEFAULT))
        )

        val postgres = PostgresDialect()
        assertEquals("postgresql", postgres.name)
        assertEquals("varchar", postgres.sqlType(DbType.OTHER))
        assertEquals(
            " for update skip locked",
            postgres.forUpdateSuffix(ForUpdate(LockMode.UPDATE, LockWait.SKIP_LOCKED))
        )

        val sqlite = SQLiteDialect()
        assertEquals("sqlite", sqlite.name)
        assertEquals("`t`", sqlite.quoteIdentifier("t"))
        assertTrue(sqlite.supportsUpsert())
        assertFalse(sqlite.supportsNoIdUpsert())

        val oracle = OracleDialect()
        assertEquals("oracle", oracle.name)
        assertEquals("varchar2", oracle.sqlType(DbType.STRING))
        assertEquals(
            "select * from t where id = ? offset ? fetch first ? rows only",
            oracle.paginate(command, 10, 20).sql
        )

        val sqlServer = SqlServerDialect()
        assertEquals("sqlserver", sqlServer.name)
        assertEquals("char(36)", sqlServer.sqlType(DbType.UUID))
        assertEquals(
            "select * from t where id = ? offset ? rows fetch next ? rows only",
            sqlServer.paginate(command, 10, 20).sql
        )

        val tiDb = TiDBDialect()
        assertEquals("tidb", tiDb.name)
        assertTrue(tiDb.supportsUpsert())
        assertFalse(tiDb.isForeignKeySupported())
    }

    @Test
    fun testNativeDialectJsonHelpers() {
        val dialect = DefaultDialect()
        val expectedType: PlatformClass<*> = platformClassOf(String::class)
        assertEquals(expectedType, dialect.jsonBaseType)
        assertEquals("abc", dialect.jsonToBaseValue("abc"))
        assertEquals("abc", dialect.baseValueToJson("abc"))
        assertNull(dialect.jsonToBaseValue(null))
        assertNull(dialect.baseValueToJson(null))
    }
}
