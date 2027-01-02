package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.Dialect.*

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import java.math.BigDecimal
import java.sql.Time
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.OffsetTime
import java.time.ZonedDateTime
import java.util.UUID

open class DefaultDialect protected constructor() : Dialect {

    companion object {
        @JvmField
        val INSTANCE: DefaultDialect = DefaultDialect()
    }

    override fun paginate(ctx: PaginationContext) {
        ctx.origin().space().sql("limit ").variable(ctx.getLimit())
        if (ctx.getOffset() > 0) {
            ctx.sql(" offset ").variable(ctx.getOffset())
        }
    }

    override fun sqlType(elementType: Class<*>): String? = when (elementType) {
        String::class.java -> "varchar"
        UUID::class.java -> "varchar"
        Boolean::class.java -> "boolean"
        Byte::class.java -> "tinyint"
        Short::class.java -> "smallint"
        Int::class.java -> "int"
        Long::class.java -> "bigint"
        Float::class.java -> "float"
        Double::class.java -> "double"
        BigDecimal::class.java -> "decimal"
        java.sql.Date::class.java, LocalDate::class.java -> "date"
        Time::class.java, LocalTime::class.java -> "time"
        OffsetTime::class.java -> "time"
        java.util.Date::class.java, Timestamp::class.java -> "timestamp"
        LocalDateTime::class.java -> "datetime"
        OffsetDateTime::class.java, ZonedDateTime::class.java -> "datetime"
        else -> null
    }

    override fun update(ctx: UpdateContext) {
        ctx
            .sql("update ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.SET)
            .appendAssignments()
            .leave()
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
            .appendPredicates()
            .leave()
    }

    override fun upsert(ctx: UpsertContext) {
        throw UnsupportedOperationException(
            "The upsert is not supported by \"${javaClass.name}\""
        )
    }

    override fun toString(): String = javaClass.name

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        if (forUpdate.getLockMode() == LockMode.UPDATE && forUpdate.getLockWait() === LockWait.DEFAULT) {
            builder.sql(" for update")
        } else {
            throw IllegalArgumentException("Illegal for update$forUpdate")
        }
    }
}
