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

open class SqlServerDialect : DefaultDialect() {

    override fun isTupleSupported(): Boolean = false

    override fun isDeletedAliasRequired(): Boolean = true

    override fun getDeleteJoin(): DeleteJoin =
        DeleteJoin(DeleteJoin.From.AS_JOIN)

    override fun isUpdateAliasRequired(): Boolean = true

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "varchar"
        UUID::class.java -> "char(36)"
        Boolean::class.java -> "boolean"
        Byte::class.java -> "tinyint"
        Short::class.java -> "smallint"
        Int::class.java -> "int"
        Long::class.java -> "bigint"
        Float::class.java -> "float"
        Double::class.java -> "real"
        BigDecimal::class.java -> "decimal"
        java.sql.Date::class.java, LocalDate::class.java -> "date"
        java.sql.Time::class.java, LocalTime::class.java -> "time"
        OffsetTime::class.java -> "datetime"
        java.util.Date::class.java, java.sql.Timestamp::class.java -> "datetime"
        LocalDateTime::class.java -> "datetime"
        OffsetDateTime::class.java, ZonedDateTime::class.java -> "datetime"
        else -> null
    }

    override fun paginate(ctx: PaginationContext) {
        ctx
            .origin()
            .sql(" offset ")
            .variable(ctx.getOffset())
            .sql(" rows fetch next ")
            .variable(ctx.getLimit())
            .sql(" rows only")
    }

    override fun renderLPad(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expression: Ast,
        length: Ast,
        padString: Ast
    ) {
        //right(replicate(padding, length) + expression, length)
        builder
            .sql("right(replicate(")
            .ast(padString, currentPrecedence)
            .sql(", ")
            .ast(length, currentPrecedence)
            .sql(") + ")
            .ast(expression, currentPrecedence)
            .sql(", ")
            .ast(length, currentPrecedence)
            .sql(")")
    }

    override fun renderRPad(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expression: Ast,
        length: Ast,
        padString: Ast
    ) {
        //left(expression + replicate(padding, length), length)
        builder.sql("left(")
            .ast(expression, currentPrecedence)
            .sql(" + replicate(")
            .ast(padString, currentPrecedence)
            .sql(", ")
            .ast(length, currentPrecedence)
            .sql("), ")
            .ast(length, currentPrecedence)
            .sql(")")
    }

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        builder.sql("charindex(")
            .ast(subStrAst, currentPrecedence)
            .sql(", ")
            .ast(expressionAst, currentPrecedence)
        if (startAst != null) {
            builder.sql(", ")
                .ast(startAst, currentPrecedence)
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
            SqlTimeUnit.NANOSECONDS -> " * 1000000"
            SqlTimeUnit.MICROSECONDS -> " * 1000"
            SqlTimeUnit.MILLISECONDS -> ""
            SqlTimeUnit.SECONDS -> " / 1000"
            SqlTimeUnit.MINUTES -> " / 60000"
            SqlTimeUnit.HOURS -> " / 3600000"
            SqlTimeUnit.DAYS -> " / 86400000"
            SqlTimeUnit.WEEKS -> " / 86400000 / 7.0"
            SqlTimeUnit.MONTHS -> " / 86400000 / 30.44"
            SqlTimeUnit.QUARTERS -> " / 86400000 / 91.31"
            SqlTimeUnit.YEARS -> " / 86400000 / 365.24"
            SqlTimeUnit.DECADES -> " / 86400000 / 3652.4"
            SqlTimeUnit.CENTURIES -> " / 86400000 / 36524.0"
            else -> throw IllegalStateException(
                "Time diff by unit \"$timeUnit\" is not supported by \"${javaClass.name}\""
            )
        }
        builder.sql("datediff(millisecond, ")
        builder.ast(expressionAst, 0)
        builder.sql(", ")
        builder.ast(otherAst, 0)
        builder.sql(")").sql(op)
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        if (forUpdate.getLockMode() != LockMode.UPDATE) {
            throw IllegalArgumentException("SqlServer only supports LockMode.UPDATE")
        }
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.DEFAULT) {
            builder.sql(" with(updlock, rowlock)")
        } else if (wait === LockWait.SKIP_LOCKED) {
            builder.sql(" with(updlock, rowlock, readpast)")
        } else {
            throw IllegalArgumentException("SqlServer does not support $wait")
        }
    }
}
