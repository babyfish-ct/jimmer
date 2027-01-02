package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.InheritanceInfo
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.JoinedTableDissociateAction
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TableUsageCollector
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.MutableDelete
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.dialect.DeleteJoin
import org.babyfish.jimmer.sql.dialect.UpdateJoin
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.sql.Connection
import java.util.ArrayList
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashSet

open class MutableDeleteImpl : AbstractMutableStatementImpl, MutableDelete {

    private val deleteQuery: MutableRootQueryImpl<TableEx<*>>

    private var isDissociationDisabled: Boolean = false

    private var mode: DeleteMode = DeleteMode.AUTO

    private var typeMatchMode: TypeMatchMode = TypeMatchMode.AUTO

    private var typeMatchPredicateApplied: Boolean = false

    private enum class DirectRenderMode {
        NONE,
        PLAIN,
        DELETE_JOIN,
        UPDATE_JOIN,
        ID_SUB_QUERY
    }

    constructor(sqlClient: JSqlClientImplementor, immutableType: ImmutableType) :
        super(sqlClient, immutableType) {
        deleteQuery = MutableRootQueryImpl(
            StatementContext(ExecutionPurpose.delete(QueryReason.CANNOT_DELETE_DIRECTLY)),
            sqlClient,
            immutableType
        )
        mode = DeleteMode.AUTO
    }

    constructor(sqlClient: JSqlClientImplementor, table: TableProxy<*>) :
        super(sqlClient, MutationQuerySupport.requireMutationTarget(table)) {
        deleteQuery = MutableRootQueryImpl(
            StatementContext(ExecutionPurpose.delete(QueryReason.CANNOT_DELETE_DIRECTLY)),
            sqlClient,
            table
        )
        mode = DeleteMode.AUTO
    }

    override fun <T : org.babyfish.jimmer.sql.ast.table.spi.TableLike<*>> getTable(): T =
        deleteQuery.getTable<T>()

    override val tableLikeImplementor: TableImplementor<*>
        get() = deleteQuery.tableLikeImplementor as TableImplementor<*>

    override val parent: AbstractMutableStatementImpl?
        get() = null

    override val context: StatementContext
        get() = deleteQuery.context

    override fun where(vararg predicates: Predicate?): MutableDelete {
        deleteQuery.where(*predicates)
        return this
    }

    override fun whereByFilter(
        tableImplementor: TableImplementor<*>,
        predicates: List<@JvmSuppressWildcards Predicate>
    ) {
        deleteQuery.whereByFilter(tableImplementor, predicates)
    }

    override fun disableDissociation(): MutableDelete {
        isDissociationDisabled = true
        return this
    }

    override fun setMode(mode: DeleteMode): MutableDelete {
        this.mode = mode
        return this
    }

    override fun setTypeMatchMode(mode: TypeMatchMode): MutableDelete {
        this.typeMatchMode = mode
        return this
    }

    override fun execute(con: Connection?): Int =
        sqlClient.connectionManager.execute(con) { connection ->
            executeImpl(connection)
        }

    protected override fun onFrozen(astContext: AstContext) {
        deleteQuery.freeze(astContext)
    }

    private fun applyTypeMatchPredicate() {
        if (typeMatchPredicateApplied) {
            return
        }
        typeMatchPredicateApplied = true
        val type = tableLikeImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo ?: return
        val resolvedMode = TypeMatchModes.resolve(type, typeMatchMode)
        if (resolvedMode == TypeMatchMode.EXACT && !type.isInstantiable) {
            throw ExecutionException(
                "Cannot delete inheritance entity type \"" +
                    type +
                    "\" exactly because it is abstract. Delete an instantiable type or use " +
                    TypeMatchMode.POLYMORPHIC +
                    " type match mode."
            )
        }
        val manualPredicateRequired =
            type === inheritanceInfo.rootType ||
                (resolvedMode == TypeMatchMode.EXACT && type.hasDerivedTypes())
        if (!manualPredicateRequired) {
            return
        }
        val deletedTypes = InheritanceMutationUtils.deletedTypes(
            inheritanceInfo,
            type,
            typeMatchMode
        )
        val values = InheritanceMutationUtils.discriminatorValues(inheritanceInfo, deletedTypes)
        if (values.isEmpty()) {
            return
        }
        val table = tableLikeImplementor
        val expr: PropExpression<Any?> =
            table.get<Any?>(inheritanceInfo.getDiscriminatorProp(type), false)
        deleteQuery.where(
            if (values.size == 1) expr.eq(values[0]) else expr.`in`(values)
        )
    }

    private fun executeImpl(con: Connection): Int {
        val sqlClient = sqlClient
        if (sqlClient.isTargetTransferable) {
            Executor.validateMutationConnection(con)
        }
        val table = tableLikeImplementor
        val execution = prepareExecution(sqlClient, table)
        if (execution.directRenderMode != DirectRenderMode.NONE) {
            return executeDirectly(
                con,
                execution.astContext,
                execution.logicalDeleted,
                execution.directRenderMode,
                execution.joinedTypeBranchTableRequired
            )
        }
        return executeByDeleter(con, sqlClient, table, execution.binLogOnly)
    }

    private fun prepareExecution(
        sqlClient: JSqlClientImplementor,
        table: TableImplementor<*>
    ): DeleteExecution {
        val astContext = AstContext(sqlClient)
        deleteQuery.applyVirtualPredicates(astContext)
        deleteQuery.applyGlobalFilters(astContext, context.filterLevel, null)
        applyTypeMatchPredicate()

        deleteQuery.freeze(astContext)
        val joinedTypeBranchTableRequired = analyzeTableUsage(astContext, table)
        val logicalDeleted = resolveLogicalDeleted(table)

        val binLogOnly = sqlClient.triggerType == TriggerType.BINLOG_ONLY
        val directlyEligible = binLogOnly &&
            isDirectlyDeletableByDissociation(logicalDeleted) &&
            isDirectlyDeletableByInheritance(logicalDeleted)
        val directRenderMode = if (directlyEligible) {
            directRenderMode(astContext, logicalDeleted, joinedTypeBranchTableRequired)
        } else {
            DirectRenderMode.NONE
        }

        return DeleteExecution(
            astContext,
            logicalDeleted,
            binLogOnly,
            joinedTypeBranchTableRequired,
            directRenderMode
        )
    }

    private fun analyzeTableUsage(
        astContext: AstContext,
        table: TableImplementor<*>
    ): Boolean {
        astContext.pushStatement(deleteQuery)
        try {
            val visitor = TableUsageCollector(astContext)
            visitor.visitStatement(this)
            for (predicate in deleteQuery.unfrozenPredicates()) {
                (predicate as Ast).accept(visitor)
            }
            val tableUsages = visitor.toTableUsages()
            tableUsages.applyUsedStatesTo(astContext)
            tableUsages.allocateAndBindAliases(astContext)
            visitor.applyJoinedTypeStageTablesTo(astContext)
            return visitor.isJoinedTypeBranchTableRequired(table)
        } finally {
            astContext.popStatement()
        }
    }

    private fun resolveLogicalDeleted(table: TableImplementor<*>): Boolean {
        val logicalDeletedInfo = table.immutableType.logicalDeletedInfo
        return when (mode) {
            DeleteMode.PHYSICAL -> false
            DeleteMode.LOGICAL -> {
                if (logicalDeletedInfo == null) {
                    throw ExecutionException(
                        "The mode of the delete statement cannot be \"" +
                            DeleteMode.LOGICAL.name +
                            "\" because the deleted entity type \"" +
                            table.immutableType +
                            "\" does not support logical deleted"
                    )
                }
                true
            }
            else -> logicalDeletedInfo != null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun executeByDeleter(
        con: Connection,
        sqlClient: JSqlClientImplementor,
        table: TableImplementor<*>,
        binLogOnly: Boolean
    ): Int {
        var ids: List<Any?>? = null
        var rows: List<ImmutableSpi>? = null
        if (binLogOnly) {
            ids = deleteQuery
                .select(table.get<Any?>(table.immutableType.idProp!!))
                .distinct()
                .execute(con)
            if (ids.isEmpty()) {
                return 0
            }
        } else {
            rows = deleteQuery
                .select(table as Selection<ImmutableSpi>)
                .execute(con)
            if (rows.isEmpty()) {
                return 0
            }
        }
        val deleter = Deleter(
            table.immutableType,
            DeleteCommandImpl.OptionsImpl(sqlClient, con, mode, typeMatchMode),
            con,
            if (binLogOnly) null else MutationTrigger(),
            HashMap()
        )
        if (ids != null) {
            deleter.addIds(ids)
        } else {
            deleter.addRows(rows!!)
        }
        return deleter.execute().totalAffectedRowCount
    }

    private class DeleteExecution(
        val astContext: AstContext,
        val logicalDeleted: Boolean,
        val binLogOnly: Boolean,
        val joinedTypeBranchTableRequired: Boolean,
        val directRenderMode: DirectRenderMode
    )

    private fun isDirectlyDeletableByDissociation(logicalDeleted: Boolean): Boolean {
        if (isDissociationDisabled) {
            return true
        }
        val strategy = sqlClient.metadataStrategy
        for (type in directlyDeletedDissociationTypes(logicalDeleted)) {
            val info = sqlClient.entityManager.getDissociationInfo(type)
            if (info != null && !info.isDirectlyDeletable(strategy)) {
                return false
            }
        }
        return true
    }

    private fun directlyDeletedDissociationTypes(logicalDeleted: Boolean): Collection<ImmutableType> {
        val type = tableLikeImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (logicalDeleted ||
            inheritanceInfo == null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            inheritanceInfo.joinedTableDissociateAction == JoinedTableDissociateAction.DELETE
        ) {
            return Collections.singleton(type)
        }
        val types = LinkedHashSet<ImmutableType>()
        types.add(inheritanceInfo.rootType)
        types.addAll(InheritanceMutationUtils.deletedTypes(inheritanceInfo, type, typeMatchMode))
        return types
    }

    private fun isDirectlyDeletableByInheritance(logicalDeleted: Boolean): Boolean {
        val type = tableLikeImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (inheritanceInfo == null || logicalDeleted) {
            return true
        }
        if (inheritanceInfo.strategy != InheritanceType.JOINED) {
            return true
        }
        if (inheritanceInfo.joinedTableDissociateAction != JoinedTableDissociateAction.DELETE) {
            return true
        }
        return type === inheritanceInfo.rootType &&
            TypeMatchModes.resolve(type, typeMatchMode) == TypeMatchMode.EXACT
    }

    private fun directRenderMode(
        astContext: AstContext,
        logicalDeleted: Boolean,
        joinedTypeBranchTableRequired: Boolean
    ): DirectRenderMode {
        val table = tableLikeImplementor
        if (!joinedTypeBranchTableRequired && !MutationJoinRenderSupport.hasUsedChild(table, astContext)) {
            return DirectRenderMode.PLAIN
        }
        if (logicalDeleted) {
            val updateJoin: UpdateJoin? = sqlClient.dialect.getUpdateJoin()
            if (updateJoin != null &&
                (
                    updateJoin.getFrom() == UpdateJoin.From.UNNECESSARY ||
                        updateJoin.getFrom() == UpdateJoin.From.AS_JOIN &&
                        !MutationJoinRenderSupport.hasFirstLevelJoinUnsupportedByFromOnly(table, astContext)
                    )
            ) {
                return DirectRenderMode.UPDATE_JOIN
            }
        } else {
            val deleteJoin = sqlClient.dialect.getDeleteJoin()
            if (deleteJoin != null &&
                (deleteJoin.from != DeleteJoin.From.AS_USING ||
                    !MutationJoinRenderSupport.hasFirstLevelJoinUnsupportedByFromOnly(table, astContext))
            ) {
                return DirectRenderMode.DELETE_JOIN
            }
        }
        return if (sqlClient.dialect.isTableOfSubQueryMutable()) {
            DirectRenderMode.ID_SUB_QUERY
        } else {
            DirectRenderMode.NONE
        }
    }

    private fun executeDirectly(
        con: Connection,
        astContext: AstContext,
        logicalDeleted: Boolean,
        directRenderMode: DirectRenderMode,
        joinedTypeBranchTableRequired: Boolean
    ): Int {
        astContext.pushStatement(deleteQuery)
        if (joinedTypeBranchTableRequired) {
            astContext.pushJoinedTypeBranchTable(tableLikeImplementor)
        }
        try {
            val builder = SqlBuilder(astContext)
            renderDirectly(builder, logicalDeleted, directRenderMode, joinedTypeBranchTableRequired)
            return executeDirectSql(con, builder)
        } finally {
            if (joinedTypeBranchTableRequired) {
                astContext.popJoinedTypeBranchTable()
            }
            astContext.popStatement()
        }
    }

    private fun executeDirectSql(con: Connection, builder: SqlBuilder): Int {
        val sqlResult: Tuple3<String, List<Any?>, List<Int>?> = builder.build()
        return sqlClient.executor.execute(
            Executor.Args(
                sqlClient,
                con,
                sqlResult._1,
                sqlResult._2,
                sqlResult._3,
                ExecutionPurpose.delete(QueryReason.NONE),
                null,
                null
            ) { stmt, _ -> stmt.executeUpdate() }
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun renderDirectly(
        builder: SqlBuilder,
        logicalDeleted: Boolean,
        directRenderMode: DirectRenderMode,
        joinedTypeBranchTableRequired: Boolean
    ) {
        val predicate = deleteQuery.getPredicate(builder.astContext)
        val table = tableLikeImplementor
        if (logicalDeleted) {
            if (directRenderMode == DirectRenderMode.ID_SUB_QUERY) {
                renderLogicalDeleteWithIdSubQuery(builder)
                return
            }
            if (directRenderMode == DirectRenderMode.UPDATE_JOIN) {
                renderLogicalDeleteWithUpdateJoin(builder, joinedTypeBranchTableRequired)
                return
            }
            val logicalDeletedInfo = table.immutableType.logicalDeletedInfo
            val generator = sqlClient.generatorContext.getLogicalDeletedValueGenerator(logicalDeletedInfo)
            assert(generator != null)
            val update = MutableUpdateImpl(sqlClient, table.immutableType)
            update.shareRootAliasWith(deleteQuery.tableLikeImplementor!!)
            update.set<Any?>(
                PropExpressionImpl.of(
                    update.getTable<Table<*>>(),
                    deleteQuery.type.logicalDeletedInfo!!.prop,
                    false
                ) as PropExpression<Any?>,
                generator!!.generate()
            )
            update.where(deleteQuery.getPredicate(builder.astContext))
            update.renderTo(builder)
        } else {
            if (directRenderMode == DirectRenderMode.ID_SUB_QUERY) {
                renderPhysicalDeleteWithIdSubQuery(builder)
                return
            }
            val targetType = directDeleteTargetType(false)
            builder.sql("delete")
            val deleteJoin = if (directRenderMode == DirectRenderMode.DELETE_JOIN) {
                sqlClient.dialect.getDeleteJoin()
            } else {
                null
            }
            if (sqlClient.dialect.isDeletedAliasRequired() ||
                deleteJoin != null && deleteJoin.from == DeleteJoin.From.AS_JOIN
            ) {
                builder.sql(" ")
                builder.sql(MutationRender.alias(builder, table))
            }
            if (deleteJoin != null && deleteJoin.from == DeleteJoin.From.AS_JOIN) {
                renderDeleteTarget(builder, table, targetType)
                if (joinedTypeBranchTableRequired) {
                    MutationJoinRenderSupport.renderJoinedTypeBranchJoin(builder, table)
                }
                MutationJoinRenderSupport.renderUsedJoinsNormally(builder, table)
            } else {
                renderDeleteTarget(builder, table, targetType)
                if (deleteJoin != null) {
                    renderDeleteUsing(builder, table, joinedTypeBranchTableRequired)
                }
            }
            if (predicate != null || deleteJoin != null && deleteJoin.from == DeleteJoin.From.AS_USING) {
                builder.enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.WHERE)
                if (deleteJoin != null && deleteJoin.from == DeleteJoin.From.AS_USING) {
                    if (joinedTypeBranchTableRequired) {
                        MutationJoinRenderSupport.renderJoinedTypeBranchCondition(builder, table)
                    }
                    MutationJoinRenderSupport.renderUsedJoinConditions(builder, table)
                }
                if (predicate != null) {
                    builder.separator()
                    (predicate as Ast).renderTo(builder)
                }
                builder.leave()
            }
        }
    }

    private fun renderLogicalDeleteWithUpdateJoin(
        builder: SqlBuilder,
        joinedTypeBranchTableRequired: Boolean
    ) {
        val table = tableLikeImplementor
        val predicate = deleteQuery.getPredicate(builder.astContext)
        val updateJoin = sqlClient.dialect.getUpdateJoin()!!
        val type = table.immutableType
        val strategy = sqlClient.metadataStrategy
        builder
            .sql("update ")
            .sql(type.getTableName(strategy))
        if (sqlClient.dialect.isUpdateNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(MutationRender.alias(builder, table))
        if (updateJoin.getFrom() == UpdateJoin.From.UNNECESSARY) {
            if (joinedTypeBranchTableRequired) {
                MutationJoinRenderSupport.renderJoinedTypeBranchJoin(builder, table)
            }
            MutationJoinRenderSupport.renderUsedJoinsNormally(builder, table)
        }
        renderLogicalDeletedAssignment(builder, table, updateJoin.isJoinedTableUpdatable())
        if (updateJoin.getFrom() == UpdateJoin.From.AS_JOIN) {
            builder.from().enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.COMMA)
            if (joinedTypeBranchTableRequired) {
                MutationJoinRenderSupport.renderJoinedTypeBranchFrom(builder, table)
            }
            MutationJoinRenderSupport.renderUsedJoinsAsFrom(builder, table)
            builder.leave()
            MutationJoinRenderSupport.renderDeeperJoinsAsFrom(builder, table)
        }
        if (predicate != null || updateJoin.getFrom() == UpdateJoin.From.AS_JOIN) {
            builder.enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.WHERE)
            if (updateJoin.getFrom() == UpdateJoin.From.AS_JOIN) {
                if (joinedTypeBranchTableRequired) {
                    MutationJoinRenderSupport.renderJoinedTypeBranchCondition(builder, table)
                }
                MutationJoinRenderSupport.renderUsedJoinConditions(builder, table)
            }
            if (predicate != null) {
                builder.separator()
                (predicate as Ast).renderTo(builder)
            }
            builder.leave()
        }
    }

    private fun renderDeleteUsing(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        joinedTypeBranchTableRequired: Boolean
    ) {
        builder.sql(" using ").enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.COMMA)
        if (joinedTypeBranchTableRequired) {
            MutationJoinRenderSupport.renderJoinedTypeBranchFrom(builder, table)
        }
        MutationJoinRenderSupport.renderUsedJoinsAsFrom(builder, table)
        builder.leave()
        MutationJoinRenderSupport.renderDeeperJoinsAsFrom(builder, table)
    }

    private fun renderPhysicalDeleteWithIdSubQuery(builder: SqlBuilder) {
        val table = tableLikeImplementor
        val targetType = directDeleteTargetType(false)
        builder.sql("delete")
        if (sqlClient.dialect.isDeletedAliasRequired()) {
            builder.sql(" ")
            builder.sql(MutationRender.alias(builder, table))
        }
        builder.from().sql(targetType.getTableName(sqlClient.metadataStrategy))
        if (sqlClient.dialect.isDeleteNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(MutationRender.alias(builder, table))
        builder.enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.WHERE)
        renderIdInSubQuery(builder, table, targetType)
        builder.leave()
    }

    private fun renderLogicalDeleteWithIdSubQuery(builder: SqlBuilder) {
        val table = tableLikeImplementor
        val type = table.immutableType
        val strategy = sqlClient.metadataStrategy
        builder
            .sql("update ")
            .sql(type.getTableName(strategy))
        if (sqlClient.dialect.isUpdateNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(MutationRender.alias(builder, table))
        renderLogicalDeletedAssignment(builder, table, false)
        builder.enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.WHERE)
        renderIdInSubQuery(builder, table, type)
        builder.leave()
    }

    private fun renderLogicalDeletedAssignment(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        withTargetPrefix: Boolean
    ) {
        val type = table.immutableType
        val logicalDeletedInfo = type.logicalDeletedInfo!!
        val generator = sqlClient.generatorContext.getLogicalDeletedValueGenerator(logicalDeletedInfo)
        assert(generator != null)
        val strategy = sqlClient.metadataStrategy
        builder.enter(org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder.ScopeType.SET)
        builder.separator()
        if (withTargetPrefix) {
            builder.definition(
                MutationRender.alias(builder, table),
                logicalDeletedInfo.prop.getStorage<ColumnDefinition>(strategy)!!
            )
        } else {
            builder.definition(
                logicalDeletedInfo.prop.getStorage<ColumnDefinition>(strategy)!!
            )
        }
        builder.sql(" = ")
        builder.variable(
            Variables.process(
                generator!!.generate(),
                logicalDeletedInfo.prop,
                sqlClient
            )
        )
        builder.leave()
    }

    private fun renderDeleteTarget(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        targetType: ImmutableType
    ) {
        builder.from().sql(targetType.getTableName(sqlClient.metadataStrategy))
        if (sqlClient.dialect.isDeleteNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(MutationRender.alias(builder, table))
    }

    private fun directDeleteTargetType(logicalDeleted: Boolean): ImmutableType {
        val type = tableLikeImplementor.immutableType
        val inheritanceInfo = type.inheritanceInfo
        if (!logicalDeleted &&
            inheritanceInfo != null &&
            inheritanceInfo.strategy == InheritanceType.JOINED &&
            inheritanceInfo.joinedTableDissociateAction != JoinedTableDissociateAction.DELETE
        ) {
            return inheritanceInfo.rootType
        }
        return type
    }

    private fun renderIdInSubQuery(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        targetType: ImmutableType
    ) {
        MutationQuerySupport.renderIdInSubQuery(builder, deleteQuery, table, targetType)
    }

    fun wrappedQuery(): AbstractMutableStatementImpl =
        deleteQuery
}
