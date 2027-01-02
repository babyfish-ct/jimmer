package org.babyfish.jimmer.sql.dialect.sql

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlCommandBuilder
import org.babyfish.jimmer.sql.dialect.DeleteJoin
import org.babyfish.jimmer.sql.dialect.UpdateJoin

/**
 * Pure SQL dialect contract. It describes SQL syntax, capability flags and
 * parameterized SQL generation without JDBC, ResultSet or connection types.
 */
interface SqlDialect {

    val name: String

    fun identifierQuote(): String = "\""

    fun quoteIdentifier(identifier: String): String {
        val quote = identifierQuote()
        return quote + identifier.replace(quote, quote + quote) + quote
    }

    fun sqlType(type: DbType): String = when (type) {
        DbType.BOOLEAN -> "boolean"
        DbType.BYTE -> "tinyint"
        DbType.SHORT -> "smallint"
        DbType.INT -> "int"
        DbType.LONG -> "bigint"
        DbType.FLOAT -> "float"
        DbType.DOUBLE -> "double"
        DbType.DECIMAL -> "decimal"
        DbType.STRING -> "varchar"
        DbType.BYTES -> "blob"
        DbType.DATE -> "date"
        DbType.TIME -> "time"
        DbType.TIMESTAMP -> "timestamp"
        DbType.DATE_TIME -> "datetime"
        DbType.OFFSET_TIME -> "time"
        DbType.OFFSET_DATE_TIME -> "datetime"
        DbType.ZONED_DATE_TIME -> "datetime"
        DbType.UUID -> "varchar"
        DbType.JSON -> "varchar"
        DbType.OTHER -> "varchar"
    }

    fun jdbcParameter(type: DbType? = null): String = "?"

    fun paginate(command: SqlCommand, limit: Int?, offset: Long?): SqlCommand =
        paginate(command, limit?.toLong(), offset)

    fun paginate(command: SqlCommand, limit: Long?, offset: Long?): SqlCommand {
        if (limit == null && offset == null) return command
        val builder = SqlCommandBuilder().append(command.sql)
        command.parameters.forEach { builder.addParameter(it.value, it.type) }
        if (limit != null && limit >= 0) {
            builder.append(" limit ").parameter(limit, DbType.LONG)
        }
        if (offset != null && offset > 0) {
            builder.append(" offset ").parameter(offset, DbType.LONG)
        }
        return builder.build()
    }

    fun forUpdate(
        sql: String,
        forUpdate: ForUpdate = ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)
    ): String = sql + forUpdateSuffix(forUpdate)

    fun forUpdateSuffix(forUpdate: ForUpdate): String {
        if (forUpdate.getLockMode() != LockMode.UPDATE || forUpdate.getLockWait() !== LockWait.DEFAULT) {
            throw IllegalArgumentException("The dialect `$name` does not support $forUpdate")
        }
        return " for update"
    }

    fun supportsUpsert(): Boolean = false
    fun supportsNoIdUpsert(): Boolean = supportsUpsert()
    fun supportsUpsertWithOptimisticLock(): Boolean = false
    fun supportsUpsertWithUpdateWhere(): Boolean = false
    fun supportsUpsertWithMultipleUniqueConstraints(): Boolean = true
    fun supportsUpsertWithNullableKey(): Boolean = false
    fun supportsUpsertWithConflictPredicate(): Boolean = false
    fun supportsUpdateByValuesReturning(): Boolean = false
    fun supportsUpdateReturning(): Boolean = false
    fun supportsInsertReturning(): Boolean = false
    fun supportsUpsertReturning(): Boolean = false
    fun supportsInsertBatchReturningByOrder(): Boolean = false
    fun supportsReturning(): Boolean =
        supportsInsertReturning() || supportsUpdateReturning() || supportsUpsertReturning()
    fun supportsBatch(): Boolean = true
    fun isExplicitBatchRequired(): Boolean = false
    fun isBatchDumb(): Boolean = false
    fun isIdFetchableByKeyUpdate(): Boolean = false
    fun isInsertedIdReturningRequired(): Boolean = false
    fun isTransactionAbortedByError(): Boolean = false
    fun isBatchUpdateExceptionUnreliable(): Boolean = false
    fun isIgnoreCaseLikeSupported(): Boolean = false
    fun isArraySupported(): Boolean = false
    fun isAnyEqualityOfArraySupported(): Boolean = isArraySupported()
    fun isTupleSupported(): Boolean = true
    fun isTupleComparisonSupported(): Boolean = isTupleSupported()
    fun isTupleCountSupported(): Boolean = false
    fun isMultiInsertionSupported(): Boolean = true
    fun isForeignKeySupported(): Boolean = true
    fun isTableOfSubQueryMutable(): Boolean = true
    fun isDeletedAliasRequired(): Boolean = false
    fun isDeleteNeedsAsKeyword(): Boolean = false
    fun isUpdateNeedsAsKeyword(): Boolean = false
    fun isUpdateAliasRequired(): Boolean = false
    fun isRootlessSelectionCastRequired(): Boolean = false
    fun rootlessSelectionCastType(type: DbType): String? =
        if (isRootlessSelectionCastRequired()) sqlType(type) else null
    fun arrayTypeSuffix(): String = "[]"
    fun getForEachBatchSize(): Int? = null
    fun offsetOptimizationNumField(): String? = null
    fun constantTableName(): String? = null
    fun selectIdFromSequenceSql(sequenceName: String): String? = null
    fun overrideIdentityIdSql(): String? = null
    fun maxInListSize(): Int = 1000
    fun updateJoin(): UpdateJoin? = null
    fun deleteJoin(): DeleteJoin? = null
    fun jsonBaseType(): DbType = DbType.STRING

    fun booleanLiteral(value: Boolean): String = if (value) "true" else "false"
    fun stringLiteral(value: String): String = "'" + value.replace("'", "''") + "'"
    fun concat(parts: List<String>): String = parts.joinToString(" || ")
}

open class DefaultSqlDialect(
    override val name: String = "default"
) : SqlDialect

open class H2SqlDialect : SqlDialect {
    override val name: String = "h2"
    override fun sqlType(type: DbType): String = when (type) {
        DbType.STRING -> "varchar"
        DbType.UUID -> "char(36)"
        DbType.BOOLEAN -> "boolean"
        DbType.BYTE -> "tinyint"
        DbType.SHORT -> "smallint"
        DbType.INT -> "int"
        DbType.LONG -> "bigint"
        DbType.FLOAT -> "float(24)"
        DbType.DOUBLE -> "float(53)"
        DbType.DECIMAL -> "decimal"
        DbType.DATE -> "date"
        DbType.TIME -> "time without time zone"
        DbType.OFFSET_TIME -> "time"
        DbType.TIMESTAMP -> "timestamp"
        DbType.DATE_TIME -> "timestamp"
        DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> "timestamp with time zone"
        DbType.BYTES -> "blob"
        DbType.JSON -> "json"
        DbType.OTHER -> "varchar"
    }
    override fun isIgnoreCaseLikeSupported(): Boolean = true
    override fun isArraySupported(): Boolean = true
    override fun arrayTypeSuffix(): String = " array"
    override fun isRootlessSelectionCastRequired(): Boolean = true
    override fun rootlessSelectionCastType(type: DbType): String? =
        if (type == DbType.DECIMAL) "decfloat" else super.rootlessSelectionCastType(type)
    override fun isTupleCountSupported(): Boolean = true
    override fun selectIdFromSequenceSql(sequenceName: String): String =
        "select nextval('$sequenceName')"
    override fun isIdFetchableByKeyUpdate(): Boolean = true
    override fun supportsUpsert(): Boolean = true
    override fun supportsUpsertWithUpdateWhere(): Boolean = true
    override fun supportsUpsertWithConflictPredicate(): Boolean = true
    override fun supportsUpdateByValuesReturning(): Boolean = true
    override fun supportsUpdateReturning(): Boolean = true
    override fun supportsInsertReturning(): Boolean = true
    override fun supportsUpsertReturning(): Boolean = true
    override fun supportsInsertBatchReturningByOrder(): Boolean = true
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        val mode = when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> "update"
            LockMode.SHARE -> "share"
            else -> throw IllegalArgumentException("H2 does not support LockMode.${forUpdate.getLockMode().name}")
        }
        val wait = forUpdate.getLockWait()
        return when {
            wait === LockWait.DEFAULT -> " for $mode"
            wait === LockWait.NO_WAIT -> " for $mode nowait"
            wait === LockWait.SKIP_LOCKED -> {
                if (forUpdate.getLockMode().isShared) {
                    throw IllegalArgumentException("H2 does not support SHARE and SKIP_LOCKED")
                }
                " for $mode skip locked"
            }
            else -> throw IllegalArgumentException("H2 does not support $wait")
        }
    }
}

open class MySqlSqlDialect : SqlDialect {
    override val name: String = "mysql"
    override fun identifierQuote(): String = "`"
    override fun sqlType(type: DbType): String = when (type) {
        DbType.UUID -> "char(36)"
        DbType.DATE_TIME, DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> "timestamp"
        DbType.OFFSET_TIME -> "datetime"
        DbType.JSON -> "json"
        else -> MySqlSqlTypeSupport(type)
    }
    override fun isIgnoreCaseLikeSupported(): Boolean = true
    override fun supportsUpsert(): Boolean = true
    override fun supportsBatch(): Boolean = true
    override fun updateJoin(): UpdateJoin = UpdateJoin(true, UpdateJoin.From.UNNECESSARY)
    override fun deleteJoin(): DeleteJoin = DeleteJoin(DeleteJoin.From.AS_JOIN)
    override fun isDeletedAliasRequired(): Boolean = true
    override fun supportsUpsertWithMultipleUniqueConstraints(): Boolean = false
    override fun isIdFetchableByKeyUpdate(): Boolean = true
    override fun isTableOfSubQueryMutable(): Boolean = false
    override fun paginate(command: SqlCommand, limit: Int?, offset: Long?): SqlCommand =
        paginate(command, limit?.toLong(), offset)

    override fun paginate(command: SqlCommand, limit: Long?, offset: Long?): SqlCommand {
        val builder = SqlCommandBuilder().append(command.sql)
        command.parameters.forEach { builder.addParameter(it.value, it.type) }
        if (offset != null && offset > 0) {
            builder.append(" limit ").parameter(offset, DbType.LONG)
            builder.append(", ").parameter(limit ?: Long.MAX_VALUE, DbType.LONG)
        } else if (limit != null) {
            builder.append(" limit ").parameter(limit, DbType.LONG)
        }
        return builder.build()
    }
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        val mode = when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> "update"
            LockMode.SHARE -> "share"
            else -> throw IllegalArgumentException("MySQL8 does not support ${forUpdate.getLockMode()}")
        }
        val wait = forUpdate.getLockWait()
        return when {
            wait === LockWait.DEFAULT -> " for $mode"
            wait === LockWait.NO_WAIT -> " for $mode nowait"
            wait === LockWait.SKIP_LOCKED -> {
                if (forUpdate.getLockMode().isShared) {
                    throw IllegalArgumentException("MySQL8 does not support SHARE and SKIP_LOCKED")
                }
                " for $mode skip locked"
            }
            else -> throw IllegalArgumentException("MySQL8 does not support $wait")
        }
    }
}

private fun MySqlSqlTypeSupport(type: DbType): String = when (type) {
    DbType.BOOLEAN -> "boolean"
    DbType.BYTE -> "tinyint"
    DbType.SHORT -> "smallint"
    DbType.INT -> "int"
    DbType.LONG -> "bigint"
    DbType.FLOAT -> "float"
    DbType.DOUBLE -> "double"
    DbType.DECIMAL -> "decimal"
    DbType.STRING -> "varchar"
    DbType.BYTES -> "blob"
    DbType.DATE -> "date"
    DbType.TIME -> "time"
    DbType.TIMESTAMP -> "timestamp"
    else -> "varchar"
}

class MySql5SqlDialect : SqlDialect by MySqlSqlDialectBase() {
    override val name: String = "mysql5"
    override fun supportsUpsert(): Boolean = false
    override fun supportsReturning(): Boolean = false
    override fun getForEachBatchSize(): Int = Int.MIN_VALUE
    override fun isExplicitBatchRequired(): Boolean = true
    override fun isBatchDumb(): Boolean = true
    override fun isTableOfSubQueryMutable(): Boolean = false
    override fun isDeletedAliasRequired(): Boolean = true
    override fun updateJoin(): UpdateJoin = UpdateJoin(true, UpdateJoin.From.UNNECESSARY)
    override fun deleteJoin(): DeleteJoin = DeleteJoin(DeleteJoin.From.AS_JOIN)
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        if (forUpdate.getLockMode().isShared || forUpdate.getLockWait() !== LockWait.DEFAULT) {
            throw IllegalArgumentException("MySql5 only supports LockMode.UPDATE and LockWait.DEFAULT")
        }
        return " for update"
    }
}

private open class MySqlSqlDialectBase : SqlDialect by MySqlSqlDialect() {
    override val name: String = "mysql5-base"
    override fun supportsUpsert(): Boolean = false
    override fun getForEachBatchSize(): Int = Int.MIN_VALUE
    override fun isExplicitBatchRequired(): Boolean = true
    override fun isBatchDumb(): Boolean = true
}

class MariaDbSqlDialect : SqlDialect by MySqlSqlDialect() {
    override val name: String = "mariadb"
    override fun supportsReturning(): Boolean = true
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        val wait = forUpdate.getLockWait()
        val base = when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> " for update"
            LockMode.SHARE -> " lock in share mode"
            else -> throw IllegalArgumentException("MariaDB does not support ${forUpdate.getLockMode()}")
        }
        return when {
            wait === LockWait.DEFAULT -> base
            wait === LockWait.NO_WAIT -> "$base nowait"
            wait === LockWait.SKIP_LOCKED -> "$base skip locked"
            else -> throw IllegalArgumentException("MariaDB does not support $wait")
        }
    }
}

class PostgreSqlSqlDialect : SqlDialect by DefaultSqlDialect("postgresql") {
    override val name: String = "postgresql"
    override fun sqlType(type: DbType): String = when (type) {
        DbType.STRING -> "text"
        DbType.UUID -> "uuid"
        DbType.BOOLEAN -> "boolean"
        DbType.BYTE -> "tinyint"
        DbType.SHORT -> "smallint"
        DbType.INT -> "int"
        DbType.LONG -> "bigint"
        DbType.FLOAT, DbType.DOUBLE, DbType.DECIMAL -> "numeric"
        DbType.DATE -> "date"
        DbType.TIME -> "time"
        DbType.OFFSET_TIME -> "time with time zone"
        DbType.TIMESTAMP, DbType.DATE_TIME -> "timestamp"
        DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> "timestamp with time zone"
        DbType.BYTES -> "bytea"
        DbType.JSON -> "json"
        DbType.OTHER -> "varchar"
    }
    override fun updateJoin(): UpdateJoin = UpdateJoin(false, UpdateJoin.From.AS_JOIN)
    override fun deleteJoin(): DeleteJoin = DeleteJoin(DeleteJoin.From.AS_USING)
    override fun selectIdFromSequenceSql(sequenceName: String): String =
        "select nextval('$sequenceName')"
    override fun overrideIdentityIdSql(): String = "overriding system value"
    override fun isIgnoreCaseLikeSupported(): Boolean = true
    override fun isArraySupported(): Boolean = true
    override fun arrayTypeSuffix(): String = "[]"
    override fun isIdFetchableByKeyUpdate(): Boolean = true
    override fun isInsertedIdReturningRequired(): Boolean = true
    override fun supportsUpsert(): Boolean = true
    override fun supportsUpsertWithOptimisticLock(): Boolean = true
    override fun supportsUpsertWithUpdateWhere(): Boolean = true
    override fun supportsUpsertWithNullableKey(): Boolean = true
    override fun supportsUpsertWithConflictPredicate(): Boolean = true
    override fun supportsUpdateByValuesReturning(): Boolean = true
    override fun supportsUpdateReturning(): Boolean = true
    override fun supportsInsertReturning(): Boolean = true
    override fun supportsUpsertReturning(): Boolean = true
    override fun supportsInsertBatchReturningByOrder(): Boolean = true
    override fun isTransactionAbortedByError(): Boolean = true
    override fun isBatchUpdateExceptionUnreliable(): Boolean = true
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        val lock = when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> "update"
            LockMode.SHARE -> "share"
            LockMode.PG_NO_KEY_UPDATE -> "no key update"
            LockMode.PG_KEY_SHARE -> "key share"
        }
        return when (forUpdate.getLockWait()) {
            LockWait.DEFAULT -> " for $lock"
            LockWait.NO_WAIT -> " for $lock nowait"
            LockWait.SKIP_LOCKED -> " for $lock skip locked"
            else -> throw IllegalArgumentException("Postgres does not support ${forUpdate.getLockWait()}")
        }
    }
}

class SqliteSqlDialect : SqlDialect by DefaultSqlDialect("sqlite") {
    override val name: String = "sqlite"
    override fun identifierQuote(): String = "`"
    override fun quoteIdentifier(identifier: String): String {
        val quote = identifierQuote()
        return quote + identifier.replace(quote, quote + quote) + quote
    }
    override fun isDeleteNeedsAsKeyword(): Boolean = true
    override fun isUpdateNeedsAsKeyword(): Boolean = true
    override fun updateJoin(): UpdateJoin = UpdateJoin(false, UpdateJoin.From.AS_JOIN)
    override fun supportsUpsert(): Boolean = true
    override fun supportsUpsertWithUpdateWhere(): Boolean = true
    override fun supportsNoIdUpsert(): Boolean = false
    override fun isBatchDumb(): Boolean = true
    override fun supportsReturning(): Boolean = true
    override fun supportsInsertReturning(): Boolean = true
    override fun forUpdateSuffix(forUpdate: ForUpdate): String =
        throw IllegalArgumentException("Sqlite does not support `for update`")
}

class OracleSqlDialect : SqlDialect by DefaultSqlDialect("oracle") {
    override val name: String = "oracle"
    override fun sqlType(type: DbType): String = when (type) {
        DbType.STRING -> "varchar2"
        DbType.UUID -> "char(36)"
        DbType.BOOLEAN, DbType.BYTE, DbType.SHORT, DbType.INT, DbType.LONG, DbType.DECIMAL -> "number"
        DbType.FLOAT -> "binary_float"
        DbType.DOUBLE -> "binary_double"
        DbType.DATE -> "date"
        DbType.TIME, DbType.OFFSET_TIME -> "timestamp with time zone"
        DbType.TIMESTAMP, DbType.DATE_TIME -> "timestamp"
        DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> "timestamp with time zone"
        DbType.BYTES -> "blob"
        DbType.JSON -> "clob"
        DbType.OTHER -> "varchar2"
    }
    override fun selectIdFromSequenceSql(sequenceName: String): String =
        "select $sequenceName.nextval from dual"
    override fun offsetOptimizationNumField(): String = "ROWNUM"
    override fun isTupleComparisonSupported(): Boolean = false
    override fun isMultiInsertionSupported(): Boolean = false
    override fun constantTableName(): String = "dual"
    override fun paginate(command: SqlCommand, limit: Int?, offset: Long?): SqlCommand =
        paginate(command, limit?.toLong(), offset)
    override fun paginate(command: SqlCommand, limit: Long?, offset: Long?): SqlCommand {
        if (limit == null && offset == null) return command
        val builder = SqlCommandBuilder().append(command.sql)
        command.parameters.forEach { builder.addParameter(it.value, it.type) }
        if (offset != null && offset > 0) {
            builder.append(" offset ").parameter(offset, DbType.LONG)
        }
        if (limit != null) {
            builder.append(" fetch first ").parameter(limit, DbType.LONG).append(" rows only")
        }
        return builder.build()
    }
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        if (forUpdate.getLockMode() != LockMode.UPDATE) {
            throw IllegalArgumentException("Oracle only supports LockMode.UPDATE")
        }
        return when (forUpdate.getLockWait()) {
            LockWait.DEFAULT -> " for update"
            LockWait.NO_WAIT -> " for update nowait"
            LockWait.SKIP_LOCKED -> " for update skip locked"
            else -> throw IllegalArgumentException("Oracle does not support ${forUpdate.getLockWait()}")
        }
    }
}

class SqlServerSqlDialect : SqlDialect by DefaultSqlDialect("sqlserver") {
    override val name: String = "sqlserver"
    override fun sqlType(type: DbType): String = when (type) {
        DbType.STRING -> "varchar"
        DbType.UUID -> "char(36)"
        DbType.BOOLEAN -> "boolean"
        DbType.BYTE -> "tinyint"
        DbType.SHORT -> "smallint"
        DbType.INT -> "int"
        DbType.LONG -> "bigint"
        DbType.FLOAT -> "float"
        DbType.DOUBLE -> "real"
        DbType.DECIMAL -> "decimal"
        DbType.DATE -> "date"
        DbType.TIME -> "time"
        DbType.OFFSET_TIME, DbType.DATE_TIME, DbType.TIMESTAMP -> "datetime"
        DbType.OFFSET_DATE_TIME, DbType.ZONED_DATE_TIME -> "datetime"
        DbType.BYTES -> "varbinary"
        DbType.JSON -> "varchar"
        DbType.OTHER -> "varchar"
    }
    override fun isTupleSupported(): Boolean = false
    override fun isTupleComparisonSupported(): Boolean = false
    override fun isDeletedAliasRequired(): Boolean = true
    override fun deleteJoin(): DeleteJoin = DeleteJoin(DeleteJoin.From.AS_JOIN)
    override fun isUpdateAliasRequired(): Boolean = true
    override fun paginate(command: SqlCommand, limit: Int?, offset: Long?): SqlCommand =
        paginate(command, limit?.toLong(), offset)
    override fun paginate(command: SqlCommand, limit: Long?, offset: Long?): SqlCommand {
        if (limit == null && offset == null) return command
        val builder = SqlCommandBuilder().append(command.sql)
        command.parameters.forEach { builder.addParameter(it.value, it.type) }
        if (offset != null && offset > 0) {
            builder.append(" offset ").parameter(offset, DbType.LONG).append(" rows")
        } else {
            builder.append(" offset 0 rows")
        }
        if (limit != null) {
            builder.append(" fetch next ").parameter(limit, DbType.LONG).append(" rows only")
        }
        return builder.build()
    }
    override fun forUpdateSuffix(forUpdate: ForUpdate): String {
        if (forUpdate.getLockMode() != LockMode.UPDATE) {
            throw IllegalArgumentException("SqlServer only supports LockMode.UPDATE")
        }
        return when (forUpdate.getLockWait()) {
            LockWait.DEFAULT -> " with(updlock, rowlock)"
            LockWait.SKIP_LOCKED -> " with(updlock, rowlock, readpast)"
            else -> throw IllegalArgumentException("SqlServer does not support ${forUpdate.getLockWait()}")
        }
    }
}

class TiDbSqlDialect : SqlDialect by MySqlSqlDialect() {
    override val name: String = "tidb"
    override fun isForeignKeySupported(): Boolean = false
}
