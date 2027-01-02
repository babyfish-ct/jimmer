package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.dialect.Dialect.*

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import java.util.function.IntSupplier

/**
 * MySQL 8.x
 */
open class MySqlDialect : MySql5Dialect() {

    override fun isUpsertSupported(): Boolean = true

    override fun update(ctx: UpdateContext) {
        if (!ctx.isUpdatedByKey()) {
            super.update(ctx)
            return
        }
        ctx
            .sql("update ")
            .appendTableName()
            .enter(AbstractSqlBuilder.ScopeType.SET)
        var idAssignmentAppended = false
        if (ctx.isIdInteger()) {
            ctx
                .separator()
                .appendId()
                .sql(" = last_insert_id(")
                .appendId()
                .sql(")")
            idAssignmentAppended = true
        }
        if (ctx.hasUpdatedColumns() || !idAssignmentAppended) {
            ctx.appendAssignments()
        }
        ctx
            .leave()
            .enter(AbstractSqlBuilder.ScopeType.WHERE)
            .appendPredicates()
            .leave()
    }

    override fun upsert(ctx: UpsertContext) {
        if (ctx.isUpdateIgnored() ||
            (!ctx.hasUpdatedColumns() && !ctx.hasGeneratedId() && !ctx.isFakeUpdateRequired())
        ) {
            ctx.sql("insert ignore into ")
                .appendTableName()
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendInsertedColumns("")
                .leave()
                .sql(" values")
                .appendInsertingRows()
        } else {
            ctx.sql("insert into ")
                .appendTableName()
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendInsertedColumns("")
                .leave()
                .sql(" values")
                .appendInsertingRows()
                .sql(" on duplicate key update ")
                .enter(AbstractSqlBuilder.ScopeType.COMMA)
            var idAssignmentAppended = false
            if ((ctx.hasGeneratedId() || ctx.isFakeUpdateRequired()) && ctx.isIdInteger()) {
                ctx.separator()
                    .sql(Dialect.FAKE_UPDATE_COMMENT)
                    .sql(" ")
                    .appendId()
                    .sql(" = ")
                    .sql("last_insert_id(")
                    .appendId()
                    .sql(")")
                idAssignmentAppended = true
            }
            if (ctx.hasUpdatedColumns()) {
                if (ctx.hasUpdateCondition()) {
                    ctx.separator().appendConditionalUpdatingAssignments("values(", ")", "values(", ")")
                } else {
                    ctx.separator().appendUpdatingAssignments("", "", "values(", ")")
                }
            } else if (ctx.isFakeUpdateRequired() && !idAssignmentAppended) {
                ctx.separator().appendFakeUpdateAssignment("", "")
            }
            ctx.leave()
        }
    }

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        builder.sql(" for ")
        when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> builder.sql("update")
            LockMode.SHARE -> builder.sql("share")
            else -> throw IllegalArgumentException(
                "MySQL8 does not support the lock mode \"${forUpdate.getLockMode()}\""
            )
        }
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.NO_WAIT) {
            builder.sql(" nowait")
        } else if (wait === LockWait.SKIP_LOCKED) {
            if (forUpdate.getLockMode().isShared) {
                throw IllegalArgumentException(
                    "MySQL8 does not support LockMode.SHARE and LockWait.SKIP_LOCKED"
                )
            }
            builder.sql(" skip locked")
        } else if (wait is IntSupplier) {
            throw IllegalArgumentException(
                "MySQL8 does not support $wait"
            )
        }
    }
}
