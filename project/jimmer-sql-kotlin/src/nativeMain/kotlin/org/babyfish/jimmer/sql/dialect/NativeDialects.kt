package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.sql.*

interface Dialect : SqlDialect {

    val jsonBaseType: org.babyfish.jimmer.sql.compat.PlatformClass<*>
        get() = org.babyfish.jimmer.sql.compat.platformClassOf(String::class)

    fun jsonToBaseValue(json: String?): Any? = json

    fun baseValueToJson(baseValue: Any?): String? = baseValue as String?
}

open class DefaultDialect : Dialect, SqlDialect by DefaultSqlDialect()

class H2Dialect : Dialect, SqlDialect by H2SqlDialect()

open class MySqlDialect : Dialect, SqlDialect by MySqlSqlDialect()

open class MySql5Dialect : Dialect, SqlDialect by MySql5SqlDialect()

class MariaDbDialect : Dialect, SqlDialect by MariaDbSqlDialect()

class PostgresDialect : Dialect, SqlDialect by PostgreSqlSqlDialect()

class SQLiteDialect : Dialect, SqlDialect by SqliteSqlDialect()

class OracleDialect : Dialect, SqlDialect by OracleSqlDialect()

class SqlServerDialect : Dialect, SqlDialect by SqlServerSqlDialect()

class TiDBDialect : Dialect, SqlDialect by TiDbSqlDialect()
