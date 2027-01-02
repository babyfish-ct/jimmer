package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.Dialect.*

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.runtime.Reader
import org.postgresql.util.PGobject
import java.math.BigDecimal
import java.sql.Date
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Time
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime
import java.time.temporal.Temporal
import java.util.UUID
import java.util.function.IntSupplier

open class PostgresDialect : DefaultDialect() {

    companion object {
        private val PG_OBJECT_READER: Reader<PGobject?> = object : Reader<PGobject?> {
            @Throws(SQLException::class)
            override fun read(rs: ResultSet, ctx: Reader.Context): PGobject? =
                rs.getObject(ctx.col(), PGobject::class.java)

            override fun skip(ctx: Reader.Context) {
                ctx.col()
            }
        }

        private fun appendArrayString(builder: StringBuilder, value: String) {
            var escaped = false
            for (c in value) {
                if (c == '\\' || c < ' ') {
                    escaped = true
                    break
                }
            }
            if (escaped) {
                builder.append('E')
            }
            builder.append('\'')
            for (c in value) {
                when {
                    c == '\'' -> builder.append("''")
                    c == '\\' -> builder.append("\\\\")
                    c < ' ' -> builder.append('\\')
                        .append(('0' + (c.code shr 6)))
                        .append(('0' + ((c.code shr 3) and 7)))
                        .append(('0' + (c.code and 7)))
                    else -> builder.append(c)
                }
            }
            builder.append('\'')
        }
    }

    override fun getInsertFromSelectRenderer(): InsertFromSelectRenderer =
        InsertFromSelectRenderers.POSTGRES

    override fun getUpdateJoin(): UpdateJoin =
        UpdateJoin(false, UpdateJoin.From.AS_JOIN)

    override fun getDeleteJoin(): DeleteJoin =
        DeleteJoin(DeleteJoin.From.AS_USING)

    override fun getSelectIdFromSequenceSql(sequenceName: String): String =
        "select nextval('$sequenceName')"

    override fun getOverrideIdentityIdSql(): String = "overriding system value"

    override val jsonBaseType: Class<*>
        get() = PGobject::class.java

    @Throws(SQLException::class)
    override fun jsonToBaseValue(json: String?): Any? {
        val pgobject = PGobject()
        pgobject.setType("jsonb")
        pgobject.setValue(json)
        return pgobject
    }

    @Throws(SQLException::class)
    override fun baseValueToJson(baseValue: Any?): String? =
        if (baseValue == null) null else (baseValue as PGobject).getValue()

    override fun unknownReader(sqlType: Class<*>): Reader<*>? =
        if (sqlType == PGobject::class.java) PG_OBJECT_READER else null

    override val isIgnoreCaseLikeSupported: Boolean
        get() = true

    override fun isArraySupported(): Boolean = true

    override fun appendArrayLiteral(builder: StringBuilder, values: TypedList<*>): Boolean {
        builder.append("ARRAY[")
        var separator = false
        for (value in values) {
            if (separator) {
                builder.append(", ")
            }
            separator = true
            if (value == null) {
                builder.append("NULL")
            } else if (value is Boolean) {
                builder.append(if (value) "TRUE" else "FALSE")
            } else if (value is Number &&
                !(value is Float && !value.isFinite()) &&
                !(value is Double && !value.isFinite())
            ) {
                builder.append(value)
            } else {
                appendArrayString(builder, value.toString())
            }
        }
        builder.append("]::").append(values.sqlElementType).append("[]")
        return true
    }

    override fun arrayTypeSuffix(): String = "[]"

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "text"
        UUID::class.java -> "uuid"
        Boolean::class.java -> "boolean"
        Byte::class.java -> "tinyint"
        Short::class.java -> "smallint"
        Int::class.java -> "int"
        Long::class.java -> "bigint"
        Float::class.java, Double::class.java, BigDecimal::class.java -> "numeric"
        Date::class.java, LocalDate::class.java -> "date"
        Time::class.java, LocalTime::class.java -> "time"
        OffsetTime::class.java -> "time with time zone"
        java.util.Date::class.java, Timestamp::class.java -> "timestamp"
        LocalDateTime::class.java -> "timestamp"
        OffsetDateTime::class.java, ZonedDateTime::class.java, Instant::class.java -> "timestamp with time zone"
        else -> null
    }

    @Suppress("UNCHECKED_CAST")
    @Throws(SQLException::class)
    override fun <T : Any> getArray(rs: ResultSet, col: Int, arrayType: Class<Array<T>>): Array<T>? {
        val array = rs.getArray(col) ?: return null
        return array.getArray() as Array<T>?
    }

    fun jsonReader(): Reader<String?> = object : Reader<String?> {
        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): String? {
            val pgObject = rs.getObject(ctx.col(), PGobject::class.java)
            return pgObject?.getValue()
        }

        override fun skip(ctx: Reader.Context) {
            ctx.col()
        }
    }

    override fun isIdFetchableByKeyUpdate(): Boolean = true

    override fun isInsertedIdReturningRequired(): Boolean = true

    override fun isUpsertSupported(): Boolean = true

    override fun isUpsertWithOptimisticLockSupported(): Boolean = true

    override fun isUpsertWithUpdateWhereSupported(): Boolean = true

    override fun isUpsertWithNullableKeySupported(): Boolean = true

    override fun isUpsertWithConflictPredicateSupported(): Boolean = true

    override fun isUpdateByValuesReturningSupported(): Boolean = true

    /**
     * The PostgreSQL JDBC driver binds date/time parameters without a type,
     * and a column of a `values` table which only contains such parameters
     * is resolved as `text`, which cannot be assigned to a date/time column.
     * (Issue #1542)
     */
    override fun getUpdateByValuesSourceCastType(getter: ValueGetter): String? {
        val rawSqlType = getter.metadata().sqlType
        if (rawSqlType == null ||
            !(java.util.Date::class.java.isAssignableFrom(rawSqlType) || Temporal::class.java.isAssignableFrom(rawSqlType))
        ) {
            return null
        }
        val sqlTypeName = getter.metadata().sqlTypeName
        return sqlTypeName ?: sqlType(rawSqlType)
    }

    override fun isUpdateReturningSupported(): Boolean = true

    override fun isInsertReturningSupported(): Boolean = true

    override fun isUpsertReturningSupported(): Boolean = true

    override fun isInsertBatchReturningByOrderSupported(): Boolean = true

    override fun insertReturning(ctx: InsertReturningContext) {
        ctx
            .sql("insert into ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns()
            .leave()
            .sql(" values")
            .appendInsertingValues()
            .sql(" returning ")
            .appendReturning("")
    }

    override fun isTransactionAbortedByError(): Boolean = true

    override fun isBatchUpdateExceptionUnreliable(): Boolean = true

    override fun update(ctx: UpdateContext) {
        if (!ctx.isUpdatedByKey()) {
            super.update(ctx)
            return
        }
        ctx
            .sql("update ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.SET)
            .appendAssignments()
            .leave()
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
            .appendPredicates()
            .leave()
            .sql(" returning ")
            .appendId()
    }

    override fun updateByValues(ctx: UpdateByValuesContext) {
        ctx
            .sql("update ")
            .appendTableName()
            .sql(" tb_1_")
            .enter(AbstractSqlBuilder.ScopeType.SET)
            .appendAssignments("tb_1_.", "tb_2_.")
            .leave()
            .sql(" from ")
            .appendSource()
            .sql(" tb_2_")
            .enter(AbstractSqlBuilder.ScopeType.TUPLE)
            .appendSourceColumns()
            .leave()
            .sql(" where ")
            .appendPredicates("tb_1_.", "tb_2_.")
            .sql(" returning ")
            .appendReturning("tb_1_.")
    }

    override fun updateReturning(ctx: UpdateReturningContext) {
        ctx.appendUpdateStatementWithReturning()
    }

    override fun upsert(ctx: UpsertContext) {
        ctx.sql("insert into ")
            .appendTableName()
            .sql(" as tb_1_")
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns("")
            .leave()
            .sql(" values")
            .appendInsertingRows()
            .sql(" on conflict")
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendConflictColumns()
            .leave()
        if (ctx.hasConflictPredicate()) {
            ctx.sql(" where ").appendConflictPredicate(null)
        }
        if (ctx.isUpdateIgnored()) {
            ctx.sql(" do nothing")
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("")
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId()
            }
        } else if (ctx.hasUpdatedColumns()) {
            ctx.sql(" do update")
                .enter(AbstractSqlBuilder.ScopeType.SET)
                .appendUpdatingAssignments("tb_1_.", "", "excluded.", "")
                .leave()
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("tb_1_.", "", "excluded.", "")
            }
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("")
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId()
            }
        } else if (ctx.hasGeneratedId() || ctx.isFakeUpdateRequired()) {
            ctx.sql(" do update set ").appendFakeUpdateAssignment("tb_1_.", "")
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("tb_1_.", "", "excluded.", "")
            }
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("")
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId()
            }
        } else {
            ctx.sql(" do nothing")
        }
    }

    override fun transCacheOperatorTableDDL(): String =
        "create table JIMMER_TRANS_CACHE_OPERATOR(\n" +
            "\tID bigint generated always as identity,\n" +
            "\tIMMUTABLE_TYPE text,\n" +
            "\tIMMUTABLE_PROP text,\n" +
            "\tCACHE_KEY text not null,\n" +
            "\tREASON text\n" +
            ")"

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        if (startAst == null) {
            super.renderPosition(
                builder,
                currentPrecedence,
                subStrAst,
                expressionAst,
                null
            )
            return
        }

        // case
        //     when startAst > length(expressionAst) then 0
        //     when strpos(substring(expressionAst from startAst), subStrAst) = 0 then 0
        //     else strpos(substring(expressionAst from startAst), subStrAst) + startAst - 1
        // end
        builder
            .sql("case when ")
            .ast(startAst, currentPrecedence)
            .sql(" > length(")
            .ast(expressionAst, currentPrecedence)
            .sql(") then 0 when strpos(substring(")
            .ast(expressionAst, currentPrecedence)
            .sql(" from ")
            .ast(startAst, currentPrecedence)
            .sql("), ")
            .ast(subStrAst, currentPrecedence)
            .sql(") = 0 then 0 else strpos(substring(")
            .ast(expressionAst, currentPrecedence)
            .sql(" from ")
            .ast(startAst, currentPrecedence)
            .sql("), ")
            .ast(subStrAst, currentPrecedence)
            .sql(") + ")
            .ast(startAst, currentPrecedence)
            .sql(" - 1 end")
    }

    override fun renderTimePlus(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        valueAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder.ast(expressionAst, ExpressionPrecedences.PLUS)
        builder.sql(" + ")
        builder.ast(valueAst, ExpressionPrecedences.TIMES)

        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> builder.sql(" * interval '1 nanosecond")
            SqlTimeUnit.MICROSECONDS -> builder.sql(" * interval '1 microsecond'")
            SqlTimeUnit.MILLISECONDS -> builder.sql(" * interval '1 millisecond'")
            SqlTimeUnit.SECONDS -> builder.sql(" * interval '1 second'")
            SqlTimeUnit.MINUTES -> builder.sql(" * interval '1 minute'")
            SqlTimeUnit.HOURS -> builder.sql(" * interval '1 hour'")
            SqlTimeUnit.DAYS -> builder.sql(" * interval '1 day'")
            SqlTimeUnit.WEEKS -> builder.sql(" * interval '1 week'")
            SqlTimeUnit.MONTHS -> builder.sql(" * interval '1 month'")
            SqlTimeUnit.QUARTERS -> builder.sql(" * interval '3 month'")
            SqlTimeUnit.YEARS -> builder.sql(" * interval '1 year'")
            SqlTimeUnit.DECADES -> builder.sql(" * interval '10 year'")
            SqlTimeUnit.CENTURIES -> builder.sql(" * interval '100 year'")
            else -> throw IllegalStateException(
                "Time plus/minus by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
    }

    override fun renderTimeDiff(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        otherAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        val op = when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> " * 1000000000"
            SqlTimeUnit.MICROSECONDS -> " * 1000000"
            SqlTimeUnit.MILLISECONDS -> "*1000"
            SqlTimeUnit.SECONDS -> ""
            SqlTimeUnit.MINUTES -> " / 60"
            SqlTimeUnit.HOURS -> " / 3600"
            SqlTimeUnit.DAYS -> " / 86400"
            SqlTimeUnit.WEEKS -> " / 86400 / 7.0"
            SqlTimeUnit.MONTHS -> " / 86400 / 30.44"
            SqlTimeUnit.QUARTERS -> " / 86400 / 91.31"
            SqlTimeUnit.YEARS -> " / 86400 / 365.24"
            SqlTimeUnit.DECADES -> " / 86400 / 3652.4"
            SqlTimeUnit.CENTURIES -> " / 86400 / 36524.0"
            else -> throw IllegalStateException(
                "Time diff by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
        builder.sql("extract(epoch from ")
        builder.ast(expressionAst, 0)
        builder.sql(" - ")
        builder.ast(otherAst, 0)
        builder.sql(")").sql(op)
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        builder.sql(" for ")
        when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> builder.sql("update")
            LockMode.SHARE -> builder.sql("share")
            LockMode.PG_NO_KEY_UPDATE -> builder.sql("no key update")
            LockMode.PG_KEY_SHARE -> builder.sql("key share")
            else -> {}
        }
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.NO_WAIT) {
            builder.sql(" nowait")
        } else if (wait === LockWait.SKIP_LOCKED) {
            builder.sql(" skip locked")
        } else if (wait is IntSupplier) {
            throw IllegalArgumentException(
                "Postgres does not support $wait, please use LockWait.NO_WAIT, LockWait.SKIP_LOCKED " +
                    "or configure the \"lock_timeout\" parameter of the database session"
            )
        }
    }
}
