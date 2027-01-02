package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime
import java.util.UUID
import java.util.function.IntSupplier

open class OracleDialect : DefaultDialect() {

    companion object {
        const val OPTIMIZE_CORE_ROW_NUMBER_ALIAS = "optimize_rn__"
    }

    override fun paginate(ctx: PaginationContext) {
        val offset = ctx.getOffset()
        if (offset == 0L) {
            limit(ctx)
        } else {
            if (ctx.isIdOnly()) {
                ctx.sql("select limited__.*")
                if (ctx.isIdOnly()) {
                    ctx.sql(", rownum ").sql(OPTIMIZE_CORE_ROW_NUMBER_ALIAS)
                }
            } else {
                ctx.sql("select *")
            }
            ctx.sql(" from (")
            limit(ctx)
            ctx.sql(") limited__ where rn__ > ")
            ctx.variable(offset)
        }
    }

    private fun limit(ctx: PaginationContext) {
        val offset = ctx.getOffset()
        val limit = ctx.getLimit()
        val rnProjection = if (offset > 0) ", rownum rn__" else ""
        ctx
            .sql("select core__.*$rnProjection from (").newLine()
            .origin()
            .newLine().sql(") core__ where rownum <= ")
            .variable(offset + limit)
    }

    override fun getSelectIdFromSequenceSql(sequenceName: String): String =
        "select $sequenceName.nextval from dual"

    override fun getOffsetOptimizationNumField(): String? = "ROWNUM"

    override fun isTupleComparisonSupported(): Boolean = false

    override fun isMultiInsertionSupported(): Boolean = false

    override fun getConstantTableName(): String? = "dual"

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "varchar2"
        UUID::class.java -> "char(36)"
        Boolean::class.java, Byte::class.java, Short::class.java,
        Int::class.java, Long::class.java, BigDecimal::class.java -> "number"
        Float::class.java -> "binary_float"
        Double::class.java -> "binary_double"
        java.sql.Date::class.java, LocalDate::class.java -> "date"
        java.sql.Time::class.java, LocalTime::class.java, OffsetTime::class.java -> "timestamp with time zone"
        java.util.Date::class.java, java.sql.Timestamp::class.java -> "timestamp"
        LocalDateTime::class.java -> "timestamp"
        OffsetDateTime::class.java, ZonedDateTime::class.java -> "timestamp with time zone"
        else -> null
    }

    override fun transCacheOperatorTableDDL(): String =
        "create table JIMMER_TRANS_CACHE_OPERATOR(\n" +
            "\tID number generated always as identity,\n" +
            "\tIMMUTABLE_TYPE varchar2(128),\n" +
            "\tIMMUTABLE_PROP varchar2(128),\n" +
            "\tCACHE_KEY varchar2(64) not null,\n" +
            "\tREASON varchar2(32)\n" +
            ")"

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        builder.sql("instr(")
            .ast(expressionAst, currentPrecedence)
            .sql(", ")
            .ast(subStrAst, currentPrecedence)
        if (startAst != null) {
            builder.sql(", ")
                .ast(startAst, currentPrecedence)
        }
        builder.sql(")")
    }

    override fun renderLeft(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        lengthAst: Ast
    ) {
        // case
        //     when lengthAst <= 0 then ''
        //     when lengthAst >= length(expressionAst) then expressionAst
        //     else substr(expressionAst, 1, lengthAst)
        // end
        builder.sql("case when ")
            .ast(lengthAst, currentPrecedence)
            .sql(" <= 0 then '' ")
            .sql("when ")
            .ast(lengthAst, currentPrecedence)
            .sql(" >= length(")
            .ast(expressionAst, currentPrecedence)
            .sql(") then ")
            .ast(expressionAst, currentPrecedence)
            .sql(" else substr(")
            .ast(expressionAst, currentPrecedence)
            .sql(", 1, ")
            .ast(lengthAst, currentPrecedence)
            .sql(") end")
    }

    override fun renderRight(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        lengthAst: Ast
    ) {
        // case
        //     when lengthAst <= 0 then ''
        //     when lengthAst >= length(expressionAst) then expressionAst
        //     else substr(expressionAst, -lengthAst)
        // end
        builder.sql("case when ")
            .ast(lengthAst, currentPrecedence)
            .sql(" <= 0 then '' ")
            .sql("when ")
            .ast(lengthAst, currentPrecedence)
            .sql(" >= length(")
            .ast(expressionAst, currentPrecedence)
            .sql(") then ")
            .ast(expressionAst, currentPrecedence)
            .sql(" else substr(")
            .ast(expressionAst, currentPrecedence)
            .sql(", -")
            .ast(lengthAst, currentPrecedence)
            .sql(") end")
    }

    override fun renderSubString(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        startAst: Ast,
        lengthAst: Ast?
    ) {
        builder.sql("substr(")
            .ast(expressionAst, currentPrecedence)
            .sql(", ")
            .ast(startAst, currentPrecedence)
        if (lengthAst != null) {
            builder.sql(", ")
                .ast(lengthAst, currentPrecedence)
        }
        builder.sql(")")
    }

    override fun renderTimePlus(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        valueAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder.ast(expressionAst, currentPrecedence)
        builder.sql(" + ")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(" / 1000000000, 'second')")
            }
            SqlTimeUnit.MICROSECONDS -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(" / 1000000, 'second')")
            }
            SqlTimeUnit.MILLISECONDS -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(" / 1000, 'second')")
            }
            SqlTimeUnit.SECONDS -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(", 'second')")
            }
            SqlTimeUnit.MINUTES -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(", 'minute')")
            }
            SqlTimeUnit.HOURS -> {
                builder.sql("numtodsinterval(")
                builder.ast(valueAst, 0)
                builder.sql(", 'hour')")
            }
            SqlTimeUnit.DAYS -> builder.ast(valueAst, 0)
            SqlTimeUnit.WEEKS -> {
                builder.ast(valueAst, 0)
                builder.sql(" * 7")
            }
            SqlTimeUnit.MONTHS -> {
                builder.sql("numtoyminterval(")
                builder.ast(valueAst, 0)
                builder.sql(", 'month')")
            }
            SqlTimeUnit.QUARTERS -> {
                builder.sql("numtoyminterval(")
                builder.ast(valueAst, 0)
                builder.sql(" * 3, 'month')")
            }
            SqlTimeUnit.YEARS -> {
                builder.sql("numtoyminterval(")
                builder.ast(valueAst, 0)
                builder.sql(", 'year')")
            }
            SqlTimeUnit.DECADES -> {
                builder.sql("numtoyminterval(")
                builder.ast(valueAst, 0)
                builder.sql(" * 10, 'year')")
            }
            SqlTimeUnit.CENTURIES -> {
                builder.sql("numtoyminterval(")
                builder.ast(valueAst, 0)
                builder.sql(" * 100, 'year')")
            }
            else -> throw IllegalStateException(
                "Time plus/minus by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        if (forUpdate.getLockMode() != LockMode.UPDATE) {
            throw IllegalArgumentException(
                "Oracle only supports LockMode.UPDATE"
            )
        }
        builder.sql(" for update")
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.NO_WAIT) {
            builder.sql(" nowait")
        } else if (wait === LockWait.SKIP_LOCKED) {
            builder.sql(" skip locked")
        } else if (wait is IntSupplier) {
            val seconds = wait.getAsInt()
            builder.sql(" wait ").sql(Integer.toString(seconds))
        }
    }
}
