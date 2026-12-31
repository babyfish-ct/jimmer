package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

private fun renderInsertHead(ctx: InsertFromSelectContext, aliasTarget: Boolean) {
    ctx.sql("insert into ").appendTableName()
    if (aliasTarget) {
        ctx.sql(" as ").appendTargetAlias()
    }
    ctx.enter(AbstractSqlBuilder.ScopeType.TUPLE)
        .appendInsertColumns()
        .leave()
        .sql(" ")
}

private fun renderStrictInsert(ctx: InsertFromSelectContext) {
    renderStrictInsert(ctx, true)
}

private fun renderStrictInsert(ctx: InsertFromSelectContext, appendReturning: Boolean) {
    renderInsertHead(ctx, false)
    ctx.appendSourceSelect()
    if (appendReturning && ctx.hasReturning()) {
        ctx.sql(" returning ").appendReturning()
    }
}

object InsertFromSelectRenderers {

    @JvmField
    val DEFAULT: InsertFromSelectRenderer = DefaultRenderer()

    @JvmField
    val H2: InsertFromSelectRenderer = H2Renderer()

    @JvmField
    val POSTGRES: InsertFromSelectRenderer = ConflictClauseRenderer(true, false)

    @JvmField
    val SQLITE: InsertFromSelectRenderer = ConflictClauseRenderer(false, true)

    @JvmField
    val MYSQL: InsertFromSelectRenderer = MySqlRenderer()

    private class DefaultRenderer : InsertFromSelectRenderer {

        override fun isSupported(ctx: InsertFromSelectContext): Boolean =
            ctx.getMode() == InsertFromSelectMode.INSERT && !ctx.hasReturning()

        override fun render(ctx: InsertFromSelectContext) {
            renderStrictInsert(ctx)
        }
    }

    private class ConflictClauseRenderer(
        private val returningSupported: Boolean,
        private val wrapSourceWithWhere: Boolean
    ) : InsertFromSelectRenderer {

        override fun isSupported(ctx: InsertFromSelectContext): Boolean {
            if (ctx.hasReturning() && !returningSupported) {
                return false
            }
            if (ctx.getMode() != InsertFromSelectMode.INSERT &&
                !ctx.isNullableConflictTargetSupported()) {
                return false
            }
            return ctx.getMode() != InsertFromSelectMode.UPSERT ||
                ctx.isUpdateExpressionAliasingSupported()
        }

        override fun render(ctx: InsertFromSelectContext) {
            if (ctx.getMode() == InsertFromSelectMode.INSERT) {
                renderStrictInsert(ctx)
                return
            }
            renderInsertHead(ctx, true)
            if (wrapSourceWithWhere) {
                ctx.sql("select * from ")
                    .enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
                    .appendSourceSelect()
                    .leave()
                    .sql(" where true")
            } else {
                ctx.appendSourceSelect()
            }
            ctx.sql(" on conflict")
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .appendConflictColumns()
                .leave()
            if (ctx.hasConflictPredicate()) {
                ctx.sql(" where ").appendConflictPredicate(false)
            }
            if (ctx.getMode() == InsertFromSelectMode.INSERT_IF_ABSENT) {
                ctx.sql(" do nothing")
            } else {
                ctx.sql(" do update set ").enter(AbstractSqlBuilder.ScopeType.COMMA)
                if (ctx.hasUpdateAssignments()) {
                    ctx.appendUpdateAssignments(false, "excluded.", "")
                } else {
                    ctx.separator().appendFakeUpdateAssignment(false, true)
                }
                ctx.leave()
                if (ctx.hasUpdatePredicates()) {
                    ctx.sql(" where ")
                        .enter(AbstractSqlBuilder.ScopeType.AND)
                        .appendUpdatePredicates("excluded.", "")
                        .leave()
                }
            }
            if (ctx.hasReturning()) {
                ctx.sql(" returning ").appendReturning()
            }
        }
    }

    private class H2Renderer : InsertFromSelectRenderer {

        override fun isSupported(ctx: InsertFromSelectContext): Boolean =
            ctx.getMode() == InsertFromSelectMode.INSERT ||
                ctx.isNullableConflictTargetSupported()

        override fun render(ctx: InsertFromSelectContext) {
            if (ctx.hasReturning()) {
                ctx.sql("select ").appendReturning().sql(" from final table (")
            }
            if (ctx.getMode() == InsertFromSelectMode.INSERT) {
                renderStrictInsert(ctx, false)
            } else {
                renderMerge(ctx)
            }
            if (ctx.hasReturning()) {
                ctx.sql(")")
            }
        }

        private fun renderMerge(ctx: InsertFromSelectContext) {
            ctx.sql("merge into ")
                .appendTableName()
                .sql(" ")
                .appendTargetAlias()
                .sql(" using ")
                .appendSourceTable()
                .sql(" on ")
                .enter(AbstractSqlBuilder.ScopeType.AND)
                .appendConflictCondition()
            if (ctx.hasConflictPredicate()) {
                ctx.separator().appendConflictPredicate(true)
            }
            ctx.leave()
            if (ctx.getMode() == InsertFromSelectMode.UPSERT) {
                ctx.sql(" when matched")
                if (ctx.hasUpdatePredicates()) {
                    ctx.sql(" and ")
                        .enter(AbstractSqlBuilder.ScopeType.AND)
                        .appendUpdatePredicates(null, null)
                        .leave()
                }
                ctx.sql(" then update set ").enter(AbstractSqlBuilder.ScopeType.COMMA)
                if (ctx.hasUpdateAssignments()) {
                    ctx.appendUpdateAssignments(true, null, null)
                } else {
                    ctx.separator().appendFakeUpdateAssignment(true, true)
                }
                ctx.leave()
            }
            ctx.sql(" when not matched then insert")
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .appendInsertColumns()
                .leave()
                .enter(AbstractSqlBuilder.ScopeType.VALUES)
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .appendInsertValues()
                .leave()
                .leave()
        }
    }

    private class MySqlRenderer : InsertFromSelectRenderer {

        override fun isSupported(ctx: InsertFromSelectContext): Boolean {
            if (ctx.hasReturning()) {
                return false
            }
            if (ctx.hasConflictPredicate()) {
                return false
            }
            return when (ctx.getMode()) {
                InsertFromSelectMode.INSERT -> true
                InsertFromSelectMode.INSERT_IF_ABSENT -> false
                InsertFromSelectMode.UPSERT ->
                    ctx.isNullableConflictTargetSupported() &&
                        ctx.isSimpleInsertedValueUpdate() &&
                        ctx.isConflictTargetUnambiguous()
                else -> false
            }
        }

        override fun render(ctx: InsertFromSelectContext) {
            if (ctx.getMode() == InsertFromSelectMode.INSERT) {
                renderStrictInsert(ctx)
                return
            }
            renderInsertHead(ctx, false)
            ctx.appendSourceSelect()
                .sql(" on duplicate key update ")
                .enter(AbstractSqlBuilder.ScopeType.COMMA)
            if (ctx.hasUpdateAssignments()) {
                ctx.appendUpdateAssignments(false, "values(", ")")
            } else {
                ctx.separator().appendFakeUpdateAssignment(false, false)
            }
            ctx.leave()
        }
    }
}
