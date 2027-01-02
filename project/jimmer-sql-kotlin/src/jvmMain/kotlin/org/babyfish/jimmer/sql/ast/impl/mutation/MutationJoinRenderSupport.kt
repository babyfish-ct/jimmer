package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableLikeImplementor
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import org.babyfish.jimmer.sql.runtime.TableUsedState
import java.util.Locale

object MutationJoinRenderSupport {

    @JvmStatic
    fun hasUsedChild(table: TableImplementor<*>, astContext: AstContext): Boolean {
        for (childTable in table.realTable(astContext)) {
            if (astContext.getTableUsedState(childTable) == TableUsedState.USED) {
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun hasFirstLevelJoinUnsupportedByFromOnly(table: TableImplementor<*>, astContext: AstContext): Boolean {
        for (childTable in table.realTable(astContext)) {
            if (astContext.getTableUsedState(childTable) != TableUsedState.USED) {
                continue
            }
            val implementor = childTable.tableLikeImplementor
            if (implementor is TableImplementor<*>) {
                if (implementor.joinType != JoinType.INNER ||
                    implementor.weakJoinHandle != null
                ) {
                    return true
                }
            }
        }
        return false
    }

    @JvmStatic
    fun renderUsedJoinsAsFrom(builder: SqlBuilder, table: TableImplementor<*>) {
        for (child in table.realTable(builder.astContext)) {
            child.renderJoinAsFrom(builder, TableImplementor.RenderMode.FROM_ONLY)
        }
    }

    @JvmStatic
    fun renderUsedJoinsNormally(builder: SqlBuilder, table: TableImplementor<*>) {
        for (child in table.realTable(builder.astContext)) {
            child.renderTo(builder, false)
        }
    }

    @JvmStatic
    fun renderDeeperJoinsAsFrom(builder: SqlBuilder, table: TableImplementor<*>) {
        for (child in table.realTable(builder.astContext)) {
            child.renderJoinAsFrom(builder, TableImplementor.RenderMode.DEEPER_JOIN_ONLY)
        }
    }

    @JvmStatic
    fun renderUsedJoinConditions(builder: SqlBuilder, table: TableImplementor<*>) {
        for (child in table.realTable(builder.astContext)) {
            child.renderJoinAsFrom(builder, TableImplementor.RenderMode.WHERE_ONLY)
        }
    }

    @JvmStatic
    fun renderId(builder: SqlBuilder, table: TableImplementor<*>, targetType: ImmutableType) {
        val definition = targetType
            .idProp!!
            .getStorage<ColumnDefinition>(builder.sqlClient().metadataStrategy)!!
        val alias = MutationRender.alias(builder, table)
        if (definition.size() == 1) {
            builder.definition(alias, definition)
            return
        }
        builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
        for (columnName in definition) {
            builder.separator()
            builder.sql(alias).sql(".").sql(columnName)
        }
        builder.leave()
    }

    @JvmStatic
    fun renderJoinedTypeBranchJoin(builder: SqlBuilder, table: TableImplementor<*>) {
        builder.join(JoinType.INNER)
        renderJoinedTypeBranchFrom(builder, table)
        builder.on()
        renderJoinedTypeBranchCondition(builder, table)
    }

    @JvmStatic
    fun renderJoinedTypeBranchFrom(builder: SqlBuilder, table: TableImplementor<*>) {
        builder
            .sql(table.immutableType.getTableName(builder.sqlClient().metadataStrategy))
            .sql(" ")
            .sql(joinedTypeBranchAlias(builder, table))
    }

    @JvmStatic
    fun renderJoinedTypeBranchCondition(builder: SqlBuilder, table: TableImplementor<*>) {
        val inheritanceInfo = table.immutableType.inheritanceInfo!!
        val rootType = inheritanceInfo.rootType
        val strategy = builder.sqlClient().metadataStrategy
        val rootDefinition = rootType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
        val branchDefinition = table.immutableType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
        val rootAlias = MutationRender.alias(builder, table)
        val branchAlias = joinedTypeBranchAlias(builder, table)
        val size = rootDefinition.size()
        builder.enter(AbstractSqlBuilder.ScopeType.AND)
        for (i in 0 until size) {
            builder
                .separator()
                .sql(rootAlias)
                .sql(".")
                .sql(rootDefinition.name(i))
                .sql(" = ")
                .sql(branchAlias)
                .sql(".")
                .sql(branchDefinition.name(i))
        }
        builder.leave()
    }

    @JvmStatic
    fun joinedTypeBranchAlias(builder: SqlBuilder, table: TableImplementor<*>): String {
        return TableImplementor.joinedTypeBranchAlias(builder, table)
    }

    @JvmStatic
    fun joinedTypeStageAlias(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        stageType: ImmutableType,
        physicalType: ImmutableType
    ): String {
        val type = table.immutableType
        val inheritanceInfo = type.inheritanceInfo!!
        if (stageType == inheritanceInfo.rootType && physicalType == type) {
            return builder.astContext.tableAliasScope!!.allocateTableAlias(table)
        }
        if (stageType == type) {
            return joinedTypeBranchAlias(builder, table)
        }
        val alias = MutationRender.alias(builder, table)
        return alias +
            (if (alias.endsWith("_")) "_" else "__") +
            stageType.javaClass.simpleName.lowercase(Locale.ROOT)
    }

    @JvmStatic
    fun renderJoinedTypeStageJoin(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        targetStageType: ImmutableType,
        stageType: ImmutableType,
        stageAlias: String
    ) {
        builder.join(JoinType.INNER)
        renderJoinedTypeStageFrom(builder, stageType, stageAlias)
        builder.on()
        renderJoinedTypeStageCondition(builder, table, targetStageType, stageType, stageAlias)
    }

    @JvmStatic
    fun renderJoinedTypeStageFrom(builder: SqlBuilder, stageType: ImmutableType, stageAlias: String) {
        builder
            .sql(stageType.getTableName(builder.sqlClient().metadataStrategy))
            .sql(" ")
            .sql(stageAlias)
    }

    @JvmStatic
    fun renderJoinedTypeStageCondition(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        targetStageType: ImmutableType,
        stageType: ImmutableType,
        stageAlias: String
    ) {
        val strategy = builder.sqlClient().metadataStrategy
        val targetDefinition = targetStageType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
        val stageDefinition = stageType.idProp!!.getStorage<ColumnDefinition>(strategy)!!
        val targetAlias = MutationRender.alias(builder, table)
        val size = targetDefinition.size()
        builder.enter(AbstractSqlBuilder.ScopeType.AND)
        for (i in 0 until size) {
            builder
                .separator()
                .sql(targetAlias)
                .sql(".")
                .sql(targetDefinition.name(i))
                .sql(" = ")
                .sql(stageAlias)
                .sql(".")
                .sql(stageDefinition.name(i))
        }
        builder.leave()
    }
}
