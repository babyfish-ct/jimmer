package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.Dialect.*

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.ConstantExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.LiteralExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Timestamp
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

open class SQLiteDialect : DefaultDialect() {

    override fun getInsertFromSelectRenderer(): InsertFromSelectRenderer =
        InsertFromSelectRenderers.SQLITE

    override fun isDeleteNeedsAsKeyword(): Boolean = true

    override fun isUpdateNeedsAsKeyword(): Boolean = true

    override fun getUpdateJoin(): UpdateJoin =
        UpdateJoin(false, UpdateJoin.From.AS_JOIN)

    override fun isUpsertSupported(): Boolean = true

    override fun isUpsertWithUpdateWhereSupported(): Boolean = true

    override fun isNoIdUpsertSupported(): Boolean = false

    override fun isBatchDumb(): Boolean = true

    override fun upsert(ctx: UpsertContext) {
        ctx.sql("insert into ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendInsertedColumns("")
            .leave()
            .sql(" values")
            .appendInsertingRows()
            .sql(" on conflict")
            .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
            .appendConflictColumns()
            .leave()
        if (ctx.isUpdateIgnored()) {
            ctx.sql(" do nothing")
        } else if (ctx.hasUpdatedColumns()) {
            ctx.sql(" do update")
                .enter(AbstractSqlBuilder.ScopeType.SET)
                .appendUpdatingAssignments("", "", "excluded.", "")
                .leave()
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("", "", "excluded.", "")
            }
        } else if (ctx.hasGeneratedId() || ctx.isFakeUpdateRequired()) {
            ctx.sql(" do update set ").appendFakeUpdateAssignment("", "")
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("", "", "excluded.", "")
            }
        } else {
            ctx.sql(" do nothing")
        }
    }

    override fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        if (startAst == null) {
            builder.sql("instr(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(subStrAst, currentPrecedence)
                .sql(")")
        } else {
            // case
            //    when startAst > length(expressionAst) then 0
            //    when instr(substr(expressionAst, startAst), subStrAst) = 0 then 0
            //    else instr(substr(expressionAst, startAst), subStrAst) + startAst - 1
            // end
            builder.sql("case when ")
                .ast(startAst, currentPrecedence)
                .sql(" > length(")
                .ast(expressionAst, currentPrecedence)
                .sql(") then 0 when instr(substr(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(startAst, currentPrecedence)
                .sql("), ")
                .ast(subStrAst, currentPrecedence)
                .sql(") = 0 then 0 else instr(substr(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(startAst, currentPrecedence)
                .sql("), ")
                .ast(subStrAst, currentPrecedence)
                .sql(") + ")
                .ast(startAst, currentPrecedence)
                .sql(" - 1 end")
        }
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

    @Suppress("UNCHECKED_CAST")
    override fun renderTimePlus(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        valueAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        var value: Long
        if (valueAst is LiteralExpressionImplementor<*>) {
            value = (valueAst as LiteralExpressionImplementor<Long>).getValue()
        } else if (valueAst is ConstantExpressionImplementor<*>) {
            value = (valueAst as ConstantExpressionImplementor<Long>).getValue()
        } else {
            throw IllegalStateException("The time plus/minus only accept constant changed value")
        }
        var unit = timeUnit
        when (unit) {
            SqlTimeUnit.WEEKS -> {
                value *= 7
                unit = SqlTimeUnit.DAYS
            }
            SqlTimeUnit.QUARTERS -> {
                value *= 3
                unit = SqlTimeUnit.MONTHS
            }
            SqlTimeUnit.DECADES -> {
                value *= 10
                unit = SqlTimeUnit.YEARS
            }
            SqlTimeUnit.CENTURIES -> {
                value *= 100
                unit = SqlTimeUnit.YEARS
            }
            else -> {}
        }
        var delta = "'"
        delta += if (value < 0) value.toString() else "+$value"
        when (unit) {
            SqlTimeUnit.NANOSECONDS,
            SqlTimeUnit.MICROSECONDS,
            SqlTimeUnit.MILLISECONDS -> throw IllegalStateException(
                "Time plus/minus by unit \"$unit\" is not supported by \"${javaClass.name}\""
            )
            else -> delta += " " + unit.name.lowercase(java.util.Locale.getDefault())
        }
        delta += "'"
        val type = (expressionAst as ExpressionImplementor<*>).type
        if (OffsetDateTime::class.java.isAssignableFrom(type) ||
            ZonedDateTime::class.java.isAssignableFrom(type)
        ) {
            builder
                .sql("case when substr(")
                .ast(expressionAst, 0)
                .sql(", -6, 1) = '+' or substr(")
                .ast(expressionAst, 0)
                .sql(", -6, 1) = '-' then datetime(substr(")
                .ast(expressionAst, 0)
                .sql(", 1, length(")
                .ast(expressionAst, 0)
                .sql(") - 6), ")
                .sql(delta)
                .sql(") || substr(")
                .ast(expressionAst, 0)
                .sql(", -6, 6) else datetime(")
                .ast(expressionAst, 0)
                .sql(", ")
                .sql(delta)
                .sql(") end")
        } else {
            builder.sql("datetime(")
                .ast(expressionAst, 0)
                .sql(", ")
                .sql(delta)
                .sql(")")
        }
    }

    override fun renderTimeDiff(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        otherAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder
            .sql("(julianday(")
            .ast(expressionAst, 0)
            .sql(") - julianday(")
            .ast(otherAst, ExpressionPrecedences.PLUS)
            .sql("))")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> builder.sql(" * 86400000000000")
            SqlTimeUnit.MICROSECONDS -> builder.sql(" * 86400000000")
            SqlTimeUnit.MILLISECONDS -> builder.sql(" * 86400000")
            SqlTimeUnit.SECONDS -> builder.sql(" * 86400")
            SqlTimeUnit.MINUTES -> builder.sql(" * 1440")
            SqlTimeUnit.HOURS -> builder.sql(" * 24")
            SqlTimeUnit.DAYS -> {}
            SqlTimeUnit.WEEKS -> builder.sql(" / 7")
            SqlTimeUnit.MONTHS -> builder.sql(" / 30.44")
            SqlTimeUnit.QUARTERS -> builder.sql(" / 91.31")
            SqlTimeUnit.YEARS -> builder.sql(" / 365.24")
            SqlTimeUnit.DECADES -> builder.sql(" / 3652.4")
            SqlTimeUnit.CENTURIES -> builder.sql(" / 36524")
            else -> {}
        }
    }

    @Throws(SQLException::class)
    override fun getTimestamp(rs: ResultSet, col: Int): Timestamp? {
        val text = rs.getString(col) ?: return null
        if (text.length > 6) {
            val c = text[text.length - 6]
            if (c == '+' || c == '-') {
                val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssXXX")
                val offsetDateTime = OffsetDateTime.parse(text, formatter)
                return Timestamp.from(offsetDateTime.toInstant())
            }
        }
        return rs.getTimestamp(col)
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        throw IllegalArgumentException("Sqlite does not support `for update`")
    }
}
