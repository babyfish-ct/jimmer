package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.Dialect.*

import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.h2.value.ValueJson
import java.math.BigDecimal
import java.sql.ResultSet
import java.sql.SQLException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime
import java.util.UUID
import java.util.function.IntSupplier

open class H2Dialect : DefaultDialect() {

    override fun jdbcParameter(sqlType: Class<*>): String =
        if (sqlType == ByteArray::class.java) "?::varbinary" else "?"

    override val isIgnoreCaseLikeSupported: Boolean
        get() = true

    override fun isArraySupported(): Boolean = true

    override fun isRootlessSelectionCastRequired(): Boolean = true

    override fun getRootlessSelectionCastType(javaType: Class<*>): String? {
        // DECIMAL without a scale rounds fractional input to an integer in H2.
        return if (javaType == BigDecimal::class.java) "decfloat" else super.getRootlessSelectionCastType(javaType)
    }

    override fun getInsertFromSelectRenderer(): InsertFromSelectRenderer =
        InsertFromSelectRenderers.H2

    override fun arrayTypeSuffix(): String = " array"

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "varchar"
        UUID::class.java -> "char(36)"
        Boolean::class.java -> "boolean"
        Byte::class.java -> "tinyint"
        Short::class.java -> "smallint"
        Int::class.java -> "int"
        Long::class.java -> "bigint"
        Float::class.java -> "float(24)"
        Double::class.java -> "float(53)"
        BigDecimal::class.java -> "decimal"
        java.sql.Date::class.java, LocalDate::class.java -> "date"
        java.sql.Time::class.java, LocalTime::class.java -> "time without time zone"
        OffsetTime::class.java -> "time"
        java.util.Date::class.java, java.sql.Timestamp::class.java -> "timestamp"
        LocalDateTime::class.java -> "timestamp"
        OffsetDateTime::class.java, ZonedDateTime::class.java, Instant::class.java -> "timestamp with time zone"
        else -> null
    }

    @Throws(SQLException::class)
    override fun <T : Any> getArray(rs: ResultSet, col: Int, arrayType: Class<Array<T>>): Array<T>? =
        rs.getObject(col, arrayType)

    override val isTupleCountSupported: Boolean
        get() = true

    override fun getSelectIdFromSequenceSql(sequenceName: String): String =
        "select nextval('$sequenceName')"

    @Throws(SQLException::class)
    override fun jsonToBaseValue(json: String?): Any? =
        if (json == null) null else ValueJson.fromJson(json)

    override fun transCacheOperatorTableDDL(): String =
        "create table JIMMER_TRANS_CACHE_OPERATOR(" +
            "ID identity not null primary key," +
            "IMMUTABLE_TYPE varchar," +
            "IMMUTABLE_PROP varchar," +
            "CACHE_KEY varchar not null," +
            "REASON varchar" +
            ")"

    override fun isIdFetchableByKeyUpdate(): Boolean = true

    override fun isUpsertSupported(): Boolean = true

    override fun isUpsertWithUpdateWhereSupported(): Boolean = true

    override fun isUpsertWithConflictPredicateSupported(): Boolean = true

    override fun isUpdateByValuesReturningSupported(): Boolean = true

    override fun isUpdateReturningSupported(): Boolean = true

    override fun isInsertReturningSupported(): Boolean = true

    override fun isUpsertReturningSupported(): Boolean = true

    override fun isInsertBatchReturningByOrderSupported(): Boolean = true

    override fun insertReturning(ctx: InsertReturningContext) {
        ctx
            .sql("select ")
            .appendReturning("")
            .sql(" from final table (")
            .sql("insert into ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns()
            .leave()
            .sql(" values")
            .appendInsertingValues()
            .sql(")")
    }

    override fun updateByValues(ctx: UpdateByValuesContext) {
        ctx
            .sql("select ")
            .appendReturning("")
            .sql(" from final table (")
            .sql("merge into ")
            .appendTableName()
            .sql(" tb_1_ using")
            .appendSource()
            .sql(" tb_2_")
            .enter(AbstractSqlBuilder.ScopeType.TUPLE)
            .appendSourceColumns()
            .leave()
            .sql(" on ")
            .appendPredicates("tb_1_.", "tb_2_.")
            .sql(" when matched then update")
            .enter(AbstractSqlBuilder.ScopeType.SET)
            .appendAssignments("tb_1_.", "tb_2_.")
            .leave()
            .sql(")")
    }

    override fun updateReturning(ctx: UpdateReturningContext) {
        ctx
            .sql("select ")
            .appendReturningColumns()
            .sql(" from final table (")
            .appendUpdateStatement()
            .sql(")")
    }

    override fun upsert(ctx: UpsertContext) {
        if (ctx.isCurrentRowReturningRequired()) {
            ctx
                .sql("select ")
                .appendReturning("")
                .sql(" from final table (")
        }
        if (!ctx.isCurrentRowReturningRequired() &&
            !ctx.hasConflictPredicate() &&
            !ctx.isUpdateIgnored() &&
            !ctx.hasUpdateCondition() &&
            ctx.isComplete()
        ) {
            ctx.sql("merge into ")
                .appendTableName()
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendInsertedColumns("")
                .leave()
                .sql(" key")
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendConflictColumns()
                .leave()
                .sql(" values")
                .appendInsertingRows()
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(")")
            }
            return
        }
        ctx.sql("merge into ")
            .appendTableName()
            .sql(" tb_1_ using(values")
            .appendInsertingRows()
            .sql(")")
            .sql(" tb_2_")
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns("")
            .leave()
            .sql(" on ")

        ctx.enter(AbstractSqlBuilder.ScopeType.AND)
        for (getter in ctx.getConflictGetters()) {
            ctx.separator().sql("tb_1_.").sql(getter).sql(" = ")
            appendConflictValueFromSource(ctx, getter)
        }
        if (ctx.hasConflictPredicate()) {
            ctx.separator().appendConflictPredicate("tb_1_")
        }
        ctx.leave()
        if (!ctx.isUpdateIgnored() &&
            (ctx.hasGeneratedId() || ctx.hasUpdatedColumns() || ctx.isFakeUpdateRequired())
        ) {
            ctx.sql(" when matched")
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" and ").appendUpdateCondition("tb_1_.", "", "tb_2_.", "")
            }
            ctx.sql(" then update").enter(AbstractSqlBuilder.ScopeType.SET)
            if (ctx.hasUpdatedColumns()) {
                ctx.appendUpdatingAssignments("tb_1_.", "", "tb_2_.", "")
            } else {
                ctx.appendFakeUpdateAssignment("tb_1_.", "")
            }
            ctx.leave()
        }
        ctx.sql(" when not matched then insert")
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns("")
            .leave()
            .enter(AbstractSqlBuilder.ScopeType.VALUES)
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns("tb_2_.")
            .leave()
            .leave()
        if (ctx.isCurrentRowReturningRequired()) {
            ctx.sql(")")
        }
    }

    private fun appendConflictValueFromSource(ctx: UpsertContext, getter: ValueGetter) {
        ctx.sql("tb_2_.").sql(getter)
        if (Classes.boxTypeOf(getter.metadata().sqlType!!) != Boolean::class.javaObjectType) {
            return
        }
        var sqlTypeName = getter.metadata().sqlTypeName
        if (sqlTypeName == null) {
            sqlTypeName = sqlType(Classes.primitiveTypeOf(getter.metadata().sqlType!!))
        }
        if (sqlTypeName != null) {
            ctx.sql("::").sql(sqlTypeName)
        }
    }

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        builder.sql("locate(")
            .ast(subStrAst, currentPrecedence)
            .sql(", ")
            .ast(expressionAst, currentPrecedence)
        if (startAst != null) {
            builder.sql(", ").ast(startAst, currentPrecedence)
        }
        builder.sql(")")
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        builder.sql(" for ")
        when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> builder.sql("update")
            LockMode.SHARE -> builder.sql("share")
            else -> throw IllegalArgumentException(
                "H2 does not support LockMode.${forUpdate.getLockMode().name}"
            )
        }
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.NO_WAIT) {
            builder.sql(" nowait")
        } else if (wait === LockWait.SKIP_LOCKED) {
            if (forUpdate.getLockMode().isShared) {
                throw IllegalArgumentException(
                    "H2 does not support LockMode.SHARE and LockWait.SKIP_LOCKED"
                )
            }
            builder.sql(" skip locked")
        } else if (wait is IntSupplier) {
            throw IllegalArgumentException(
                "H2 does not support $wait"
            )
        }
    }
}
