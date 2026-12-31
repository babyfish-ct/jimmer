package org.babyfish.jimmer.sql.dialect.sql

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlCommandBuilder
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.dialect.PaginationContext
import org.babyfish.jimmer.sql.dialect.Dialect

class LegacyDialectAdapter(
    val legacy: Dialect
) : SqlDialect {

    override val name: String
        get() = legacy.javaClass.simpleName.removeSuffix("Dialect").lowercase()

    override fun paginate(command: SqlCommand, limit: Long?, offset: Long?): SqlCommand {
        if (limit == null && offset == null) return command
        val builder = SqlCommandBuilder()
        command.parameters.forEach { builder.addParameter(it.value, it.type) }
        legacy.paginate(LegacyPaginationContext(builder, limit?.toInt() ?: Int.MAX_VALUE, offset ?: 0L, command.sql))
        return builder.build()
    }

    override fun supportsUpsert(): Boolean = legacy.isUpsertSupported()

    override fun forUpdateSuffix(forUpdate: ForUpdate): String =
        builtInDialect(legacy)?.forUpdateSuffix(forUpdate)
            ?: super.forUpdateSuffix(forUpdate)

    override fun supportsReturning(): Boolean =
        legacy.isInsertReturningSupported() ||
            legacy.isUpdateReturningSupported() ||
            legacy.isUpsertReturningSupported()

    override fun supportsBatch(): Boolean = !legacy.isExplicitBatchRequired()

    override fun isIgnoreCaseLikeSupported(): Boolean = legacy.isIgnoreCaseLikeSupported
    override fun isArraySupported(): Boolean = legacy.isArraySupported()
    override fun isAnyEqualityOfArraySupported(): Boolean = legacy.isAnyEqualityOfArraySupported()
    override fun isTupleSupported(): Boolean = legacy.isTupleSupported()
    override fun isTupleComparisonSupported(): Boolean = legacy.isTupleComparisonSupported()
    override fun isTupleCountSupported(): Boolean = legacy.isTupleCountSupported
    override fun isMultiInsertionSupported(): Boolean = legacy.isMultiInsertionSupported()
    override fun isForeignKeySupported(): Boolean = legacy.isForeignKeySupported()
    override fun isTableOfSubQueryMutable(): Boolean = legacy.isTableOfSubQueryMutable()
    override fun isDeletedAliasRequired(): Boolean = legacy.isDeletedAliasRequired()
    override fun isDeleteNeedsAsKeyword(): Boolean = legacy.isDeleteNeedsAsKeyword()
    override fun isUpdateNeedsAsKeyword(): Boolean = legacy.isUpdateNeedsAsKeyword()
    override fun isUpdateAliasRequired(): Boolean = legacy.isUpdateAliasRequired()
    override fun isRootlessSelectionCastRequired(): Boolean = legacy.isRootlessSelectionCastRequired()
    override fun arrayTypeSuffix(): String = legacy.arrayTypeSuffix()
    override fun getForEachBatchSize(): Int? = legacy.getForEachBatchSize()
    override fun offsetOptimizationNumField(): String? = legacy.getOffsetOptimizationNumField()
    override fun constantTableName(): String? = legacy.getConstantTableName()
    override fun overrideIdentityIdSql(): String? = legacy.getOverrideIdentityIdSql()
    override fun maxInListSize(): Int = legacy.getMaxInListSize()
    override fun isIdFetchableByKeyUpdate(): Boolean = legacy.isIdFetchableByKeyUpdate()
    override fun isInsertedIdReturningRequired(): Boolean = legacy.isInsertedIdReturningRequired()
    override fun isExplicitBatchRequired(): Boolean = legacy.isExplicitBatchRequired()
    override fun isBatchDumb(): Boolean = legacy.isBatchDumb()
    override fun supportsNoIdUpsert(): Boolean = legacy.isNoIdUpsertSupported()
    override fun supportsUpsertWithOptimisticLock(): Boolean = legacy.isUpsertWithOptimisticLockSupported()
    override fun supportsUpsertWithUpdateWhere(): Boolean = legacy.isUpsertWithUpdateWhereSupported()
    override fun supportsUpsertWithMultipleUniqueConstraints(): Boolean = legacy.isUpsertWithMultipleUniqueConstraintSupported()
    override fun supportsUpsertWithNullableKey(): Boolean = legacy.isUpsertWithNullableKeySupported()
    override fun supportsUpsertWithConflictPredicate(): Boolean = legacy.isUpsertWithConflictPredicateSupported()
    override fun supportsUpdateByValuesReturning(): Boolean = legacy.isUpdateByValuesReturningSupported()
    override fun supportsUpdateReturning(): Boolean = legacy.isUpdateReturningSupported()
    override fun supportsInsertReturning(): Boolean = legacy.isInsertReturningSupported()
    override fun supportsUpsertReturning(): Boolean = legacy.isUpsertReturningSupported()
    override fun supportsInsertBatchReturningByOrder(): Boolean = legacy.isInsertBatchReturningByOrderSupported()
    override fun isTransactionAbortedByError(): Boolean = legacy.isTransactionAbortedByError()
    override fun isBatchUpdateExceptionUnreliable(): Boolean = legacy.isBatchUpdateExceptionUnreliable()
    override fun updateJoin(): org.babyfish.jimmer.sql.dialect.UpdateJoin? = legacy.getUpdateJoin()
    override fun deleteJoin(): org.babyfish.jimmer.sql.dialect.DeleteJoin? = legacy.getDeleteJoin()
    override fun selectIdFromSequenceSql(sequenceName: String): String? =
        try { legacy.getSelectIdFromSequenceSql(sequenceName) } catch (_: RuntimeException) { null }

    override fun sqlType(type: DbType): String = when (type) {
        DbType.BOOLEAN -> legacy.sqlType(java.lang.Boolean::class.java) ?: "boolean"
        DbType.BYTE -> legacy.sqlType(java.lang.Byte::class.java) ?: "tinyint"
        DbType.SHORT -> legacy.sqlType(java.lang.Short::class.java) ?: "smallint"
        DbType.INT -> legacy.sqlType(java.lang.Integer::class.java) ?: "integer"
        DbType.LONG -> legacy.sqlType(java.lang.Long::class.java) ?: "bigint"
        DbType.FLOAT -> legacy.sqlType(java.lang.Float::class.java) ?: "real"
        DbType.DOUBLE -> legacy.sqlType(java.lang.Double::class.java) ?: "double precision"
        DbType.DECIMAL -> legacy.sqlType(java.math.BigDecimal::class.java) ?: "decimal"
        DbType.STRING -> legacy.sqlType(java.lang.String::class.java) ?: "varchar(255)"
        DbType.BYTES -> legacy.sqlType(ByteArray::class.java) ?: "blob"
        DbType.DATE -> legacy.sqlType(java.sql.Date::class.java) ?: "date"
        DbType.TIME -> legacy.sqlType(java.sql.Time::class.java) ?: "time"
        DbType.TIMESTAMP -> legacy.sqlType(java.sql.Timestamp::class.java) ?: "timestamp"
        DbType.DATE_TIME -> legacy.sqlType(java.time.LocalDateTime::class.java) ?: "datetime"
        DbType.OFFSET_TIME -> legacy.sqlType(java.time.OffsetTime::class.java) ?: "time"
        DbType.OFFSET_DATE_TIME -> legacy.sqlType(java.time.OffsetDateTime::class.java) ?: "datetime"
        DbType.ZONED_DATE_TIME -> legacy.sqlType(java.time.ZonedDateTime::class.java) ?: "datetime"
        DbType.UUID -> legacy.sqlType(java.util.UUID::class.java) ?: "varchar"
        DbType.JSON -> legacy.sqlType(java.lang.String::class.java) ?: "varchar"
        DbType.OTHER -> "varchar(255)"
    }

    override fun jdbcParameter(type: DbType?): String {
        val cls = if (type == null) null else jdbcClassOf(type)
        return if (cls == null) "?" else legacy.jdbcParameter(cls)
    }

    override fun rootlessSelectionCastType(type: DbType): String? {
        val cls = jdbcClassOf(type) ?: return null
        return legacy.getRootlessSelectionCastType(cls)
    }

    private fun jdbcClassOf(type: DbType): Class<*>? = when (type) {
        DbType.BOOLEAN -> java.lang.Boolean::class.java
        DbType.BYTE -> java.lang.Byte::class.java
        DbType.SHORT -> java.lang.Short::class.java
        DbType.INT -> java.lang.Integer::class.java
        DbType.LONG -> java.lang.Long::class.java
        DbType.FLOAT -> java.lang.Float::class.java
        DbType.DOUBLE -> java.lang.Double::class.java
        DbType.DECIMAL -> java.math.BigDecimal::class.java
        DbType.STRING -> java.lang.String::class.java
        DbType.BYTES -> ByteArray::class.java
        DbType.DATE -> java.sql.Date::class.java
        DbType.TIME -> java.sql.Time::class.java
        DbType.TIMESTAMP -> java.sql.Timestamp::class.java
        DbType.DATE_TIME -> java.time.LocalDateTime::class.java
        DbType.OFFSET_TIME -> java.time.OffsetTime::class.java
        DbType.OFFSET_DATE_TIME -> java.time.OffsetDateTime::class.java
        DbType.ZONED_DATE_TIME -> java.time.ZonedDateTime::class.java
        DbType.UUID -> java.util.UUID::class.java
        DbType.JSON -> java.lang.String::class.java
        DbType.OTHER -> null
    }
}

private class LegacyPaginationContext(
    private val builder: SqlCommandBuilder,
    private val limit: Int,
    private val offset: Long,
    private val originalSql: String
) : PaginationContext {
    private var originApplied = false
    private var variableCount = 0

    override fun getLimit(): Int = limit
    override fun getOffset(): Long = offset
    override fun isIdOnly(): Boolean = false

    override fun origin(): PaginationContext {
        if (originApplied) {
            throw IllegalStateException("origin() can only be called once")
        }
        originApplied = true
        builder.append(originalSql)
        return this
    }

    override fun space(): PaginationContext = apply { builder.space() }
    override fun newLine(): PaginationContext = apply { builder.newLine() }
    override fun sql(sql: String): PaginationContext = apply { builder.append(sql) }

    override fun variable(value: Any): PaginationContext = apply {
        builder.addParameter(value)
        builder.append("?")
        variableCount++
    }
}

private fun builtInDialect(legacy: Dialect): SqlDialect? = when (legacy::class.simpleName) {
    "DefaultDialect" -> DefaultSqlDialect()
    "H2Dialect" -> H2SqlDialect()
    "MySqlDialect" -> MySqlSqlDialect()
    "MySql5Dialect" -> MySql5SqlDialect()
    "MariaDbDialect" -> MariaDbSqlDialect()
    "PostgresDialect" -> PostgreSqlSqlDialect()
    "SQLiteDialect" -> SqliteSqlDialect()
    "OracleDialect" -> OracleSqlDialect()
    "SqlServerDialect" -> SqlServerSqlDialect()
    "TiDBDialect" -> TiDbSqlDialect()
    else -> null
}
