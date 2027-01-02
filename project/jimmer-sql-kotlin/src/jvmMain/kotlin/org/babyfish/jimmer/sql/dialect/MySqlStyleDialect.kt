package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.math.BigDecimal
import java.sql.Date
import java.sql.Time
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime
import java.util.UUID

abstract class MySqlStyleDialect : DefaultDialect() {

    override fun getInsertFromSelectRenderer(): InsertFromSelectRenderer =
        InsertFromSelectRenderers.MYSQL

    override fun paginate(ctx: PaginationContext) {
        ctx.origin().space().sql("limit ").variable(ctx.getOffset()).sql(", ").variable(ctx.getLimit())
    }

    override fun getUpdateJoin(): UpdateJoin =
        UpdateJoin(true, UpdateJoin.From.UNNECESSARY)

    override fun getDeleteJoin(): DeleteJoin =
        DeleteJoin(DeleteJoin.From.AS_JOIN)

    override fun isDeletedAliasRequired(): Boolean = true

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "varchar"
        UUID::class.java -> "char(36)"
        Boolean::class.java -> "boolean"
        Byte::class.java -> "tinyint"
        Short::class.java -> "smallint"
        Int::class.java -> "int"
        Long::class.java -> "bigint"
        Float::class.java -> "float"
        Double::class.java -> "double"
        BigDecimal::class.java -> "decimal"
        Date::class.java, LocalDate::class.java -> "date"
        Time::class.java, LocalTime::class.java, OffsetTime::class.java -> "datetime"
        java.util.Date::class.java, Timestamp::class.java -> "timestamp"
        LocalDateTime::class.java -> "timestamp"
        OffsetDateTime::class.java, ZonedDateTime::class.java -> "timestamp"
        else -> null
    }

    override fun isUpsertWithMultipleUniqueConstraintSupported(): Boolean = false

    override fun isIdFetchableByKeyUpdate(): Boolean = true

    override fun isUpsertSupported(): Boolean = false

    override fun isTableOfSubQueryMutable(): Boolean = false

    override fun transCacheOperatorTableDDL(): String =
        "create table JIMMER_TRANS_CACHE_OPERATOR(\n" +
            "\tID bigint unsigned not null auto_increment primary key,\n" +
            "\tIMMUTABLE_TYPE varchar(128),\n" +
            "\tIMMUTABLE_PROP varchar(128),\n" +
            "\tCACHE_KEY varchar(64) not null,\n" +
            "\tREASON varchar(32)\n" +
            ") engine=innodb"

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        if (startAst != null) {
            builder.sql("locate(")
                .ast(subStrAst, currentPrecedence)
                .sql(", ")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(startAst, currentPrecedence)
                .sql(")")
        } else {
            super.renderPosition(
                builder,
                currentPrecedence,
                subStrAst,
                expressionAst,
                startAst
            )
        }
    }

    override fun renderTimePlus(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        valueAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder.sql("date_add(")
        builder.ast(expressionAst, currentPrecedence)
        builder.sql(", interval ")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> {
                builder.ast(valueAst, ExpressionPrecedences.PLUS)
                builder.sql(" / 1000 microsecond")
                builder.ast(valueAst, ExpressionPrecedences.PLUS)
                builder.sql(" microsecond")
            }
            SqlTimeUnit.MICROSECONDS -> {
                builder.ast(valueAst, ExpressionPrecedences.PLUS)
                builder.sql(" microsecond")
            }
            SqlTimeUnit.MILLISECONDS -> {
                builder.ast(valueAst, ExpressionPrecedences.PLUS)
                builder.sql(" * 1000 microsecond")
            }
            SqlTimeUnit.SECONDS -> {
                builder.ast(valueAst, 0)
                builder.sql(" second")
            }
            SqlTimeUnit.MINUTES -> {
                builder.ast(valueAst, 0)
                builder.sql(" minute")
            }
            SqlTimeUnit.HOURS -> {
                builder.ast(valueAst, 0)
                builder.sql(" hour")
            }
            SqlTimeUnit.DAYS -> {
                builder.ast(valueAst, 0)
                builder.sql(" day")
            }
            SqlTimeUnit.WEEKS -> {
                builder.ast(valueAst, 0)
                builder.sql(" week")
            }
            SqlTimeUnit.MONTHS -> {
                builder.ast(valueAst, 0)
                builder.sql(" month")
            }
            SqlTimeUnit.QUARTERS -> {
                builder.ast(valueAst, 0)
                builder.sql(" * 3 month")
            }
            SqlTimeUnit.YEARS -> {
                builder.ast(valueAst, 0)
                builder.sql(" year")
            }
            SqlTimeUnit.DECADES -> {
                builder.ast(valueAst, 0)
                builder.sql(" * 10 year")
            }
            SqlTimeUnit.CENTURIES -> {
                builder.ast(valueAst, 0)
                builder.sql(" * 100 year")
            }
            else -> throw IllegalStateException(
                "Time plus/minus by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
        builder.sql(")")
    }

    override fun renderTimeDiff(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        otherAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        val op = when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> " * 1000"
            SqlTimeUnit.MICROSECONDS -> ""
            SqlTimeUnit.MILLISECONDS -> " / 1000"
            SqlTimeUnit.SECONDS -> " / 1000000"
            SqlTimeUnit.MINUTES -> " / 60000000"
            SqlTimeUnit.HOURS -> " / 3600000000"
            SqlTimeUnit.DAYS -> " / 86400000000"
            SqlTimeUnit.WEEKS -> " / 86400000000 / 7.0"
            SqlTimeUnit.MONTHS -> " / 86400000000 / 30.44"
            SqlTimeUnit.QUARTERS -> " / 86400000000 / 91.31"
            SqlTimeUnit.YEARS -> " / 86400000000 / 365.24"
            SqlTimeUnit.DECADES -> " / 86400000000 / 3652.4"
            SqlTimeUnit.CENTURIES -> " / 86400000000 / 36524.0"
            else -> throw IllegalStateException(
                "Time diff by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
        builder.sql("timestampdiff(microsecond, ")
        builder.ast(otherAst, 0)
        builder.sql(", ")
        builder.ast(expressionAst, 0)
        builder.sql(")").sql(op)
    }
}
