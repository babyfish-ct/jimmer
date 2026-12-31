package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.query.AbstractMutableQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.ComparisonPredicates
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.stream.Collectors
import java.util.function.Function

class ChildTableOperator private constructor(
    private val parent: ChildTableOperator?,
    @JvmField val ctx: DeleteContext,
    dissociate: Boolean
) : AbstractAssociationOperator(
    ctx.options.sqlClient,
    ctx.con,
    ctx.options.isBatchForbidden,
    ctx.options.exceptionTranslator
) {

    @JvmField
    val mutationSubQueryDepth: Int

    private val queryReason: QueryReason

    @JvmField
    val disconnectingType: DisconnectingType

    private val tableName: String

    private val sourceGetters: List<ValueGetter>

    @JvmField
    val targetGetters: List<ValueGetter>

    init {
        val backProp = ctx.backProp
        if (backProp == null) {
            throw IllegalArgumentException(
                "The delete context for child table operator must have back prop"
            )
        }
        if (!backProp.isColumnDefinition) {
            throw IllegalArgumentException(
                "The delete context for child table operator is \"" +
                    backProp +
                    "\" which is not based on columns"
            )
        }
        val dissociateAction = ctx.options.getDissociateAction(ctx.path.backProp!!)
        disconnectingType = when (dissociateAction) {
            DissociateAction.CHECK -> DisconnectingType.CHECKING
            DissociateAction.SET_NULL -> DisconnectingType.SET_NULL
            DissociateAction.DELETE ->
                if (ctx.isLogicalDeleted() && (
                        dissociate ||
                            (ctx.parent != null && ctx.parent!!.isLogicalDeleted()) ||
                            !backProp.isTargetForeignKeyReal(ctx.options.sqlClient.metadataStrategy)
                    )
                ) {
                    DisconnectingType.LOGICAL_DELETE
                } else {
                    DisconnectingType.PHYSICAL_DELETE
                }
            else -> DisconnectingType.NONE
        }
        var queryReason = QueryReason.NONE
        if (disconnectingType == DisconnectingType.CHECKING) {
            queryReason = QueryReason.CHECKING
        } else if (ctx.trigger != null) {
            queryReason = QueryReason.TRIGGER
        }
        var mutationSubQueryDepth = if (parent != null) parent.mutationSubQueryDepth + 1 else 1
        if (mutationSubQueryDepth > 1 &&
            !ctx.options.sqlClient.dialect.isTableOfSubQueryMutable()
        ) {
            mutationSubQueryDepth = 0
            queryReason = QueryReason.CANNOT_MUTATE_TABLE_OF_SUB_QUERY
        } else if (mutationSubQueryDepth > ctx.options.maxCommandJoinCount) {
            mutationSubQueryDepth = 0
            queryReason = QueryReason.TOO_DEEP
        }
        this.mutationSubQueryDepth = mutationSubQueryDepth
        this.queryReason = queryReason
        this.tableName = ctx.path.type.getTableName(sqlClient.metadataStrategy)
        this.sourceGetters = ValueGetter.valueGetters(sqlClient, backProp)
        this.targetGetters = ValueGetter.valueGetters(sqlClient, ctx.path.type.idProp!!)
    }

    constructor(ctx: DeleteContext, dissociate: Boolean) : this(null, ctx, dissociate)

    private constructor(
        parent: ChildTableOperator,
        backReferenceProp: ImmutableProp
    ) : this(parent, parent.ctx.backPropOf(backReferenceProp), false)

    fun disconnect(ids: Collection<Any?>) {
        disconnect(DisconnectionArgs.delete(ids, null).withTrigger(true))
    }

    fun disconnectExcept(idPairs: IdPairs.Retain) {
        disconnectExcept(idPairs, false)
    }

    fun disconnectExcept(idPairs: IdPairs.Retain, force: Boolean) {
        disconnect(
            DisconnectionArgs.retain(idPairs, this).withTrigger(true).withForce(force)
        )
    }

    private fun disconnect(args0: DisconnectionArgs) {
        var args = args0
        if (args.isEmpty()) {
            return
        }
        if (!args.force && disconnectingType == DisconnectingType.NONE) {
            return
        }
        if (disconnectingType == DisconnectingType.NONE ||
            disconnectingType == DisconnectingType.CHECKING
        ) {
            val ids = findDisconnectingIds(args, 1)
            if (ids.isNotEmpty()) {
                ctx.throwCannotDissociateTarget()
            }
            return
        }
        if (ctx.trigger != null) {
            val rows = findDisconnectingObjects(args)
            if (rows.isEmpty()) {
                return
            }
            if (args.deletedIds == null || args.caller !== this) {
                val idPropId = ctx.path.type.idProp!!.id
                args = DisconnectionArgs.delete(
                    rows
                        .stream()
                        .map { row -> row.__get(idPropId) }
                        .collect(Collectors.toList()),
                    this
                ).withTrigger(args.fireEvents)
            }
            if (disconnectingType == DisconnectingType.LOGICAL_DELETE) {
                val generatedValue = sqlClient
                    .generatorContext
                    .getLogicalDeletedValueGenerator(ctx.path.type.logicalDeletedInfo)!!
                    .generate()
                args = args.withLogicalDeletedValue(generatedValue)
            }
            for (row in rows) {
                var prop: ImmutableProp? = null
                var value: Any? = null
                when (disconnectingType) {
                    DisconnectingType.LOGICAL_DELETE -> {
                        prop = ctx.path.type.logicalDeletedInfo!!.prop
                        value = args.logicalDeletedValueRef!!.value
                    }
                    DisconnectingType.SET_NULL -> {
                        prop = ctx.backProp
                        value = null
                    }
                    else -> {
                        prop = null
                        value = null
                    }
                }
                Deleter.fireEvent(
                    row,
                    prop,
                    value,
                    ctx.trigger!!
                )
            }
        }
        if (args.deletedIds == null || this !== args.caller) {
            val preExecutedIds = preDisconnect(args)
            if (preExecutedIds != null) {
                val subArgs = DisconnectionArgs.delete(preExecutedIds, this)
                disconnect(subArgs)
                return
            }
        }
        for (subOperator in subOperators()) {
            subOperator.disconnect(args)
        }
        if (disconnectingType.isDelete()) {
            for (middleTableOperator in middleTableOperators()) {
                middleTableOperator.disconnect(args)
            }
        }
        disconnectImpl(args)
    }

    private fun preDisconnect(args: DisconnectionArgs): List<Any?>? {
        if (queryReason == QueryReason.NONE) {
            return null
        }
        if (queryReason == QueryReason.TUPLE_IS_UNSUPPORTED && (
                args.retainedIdPairs == null || args.retainedIdPairs!!.tuples().size <= 1)
        ) {
            return null
        }
        return findDisconnectingIds(args, 0)
    }

    private fun disconnectImpl(args: DisconnectionArgs) {
        if (args.deletedIds != null) {
            val builder = SqlBuilder(AstContext(sqlClient))
            addOperationHead(builder, args, currentDepth(args))
            builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
            addPredicates(builder, args, currentDepth(args))
            builder.leave()
            val rowCount = execute(builder)
            AffectedRows.add(ctx.affectedRowCountMap, ctx.path.type, rowCount)
        } else if (targetGetters.size == 1 && sqlClient.dialect.isAnyEqualityOfArraySupported()) {
            disconnectExceptByBatch(args)
        } else {
            disconnectExceptByInPredicate(args)
        }
    }

    private fun disconnectExceptByBatch(args: DisconnectionArgs) {
        val builder = BatchSqlBuilder(sqlClient)
        addOperationHead(builder, args, currentDepth(args))
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        addPredicates(builder, args, currentDepth(args))
        builder.leave()
        val rowCount = execute(builder, args.retainedIdPairs!!.entries(), null)
        AffectedRows.add(ctx.affectedRowCountMap, ctx.path.type, rowCount)
    }

    private fun disconnectExceptByInPredicate(args: DisconnectionArgs) {
        val builder = SqlBuilder(AstContext(sqlClient))
        addOperationHead(builder, args, currentDepth(args))
        builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
        addPredicates(builder, args, currentDepth(args))
        builder.leave()
        val rowCount = execute(builder)
        AffectedRows.add(ctx.affectedRowCountMap, ctx.path.type, rowCount)
    }

    private fun <B : AbstractSqlBuilder<B>> logicSetters(
        builder: B,
        logicalDeletedInfo: LogicalDeletedInfo,
        args: DisconnectionArgs
    ) {
        builder
            .enter(AbstractSqlBuilder.ScopeType.SET)
            .logicalDeleteAssignment(logicalDeletedInfo, args.logicalDeletedValueRef, null)
            .leave()
    }

    private fun <B : AbstractSqlBuilder<B>> addOperationHead(
        builder: B,
        args: DisconnectionArgs,
        depth: Int
    ) {
        val alias = alias(depth)

        if (disconnectingType == DisconnectingType.PHYSICAL_DELETE) {
            builder.sql("delete")
            // SQL Server: delete alias from TABLE alias WHERE ...
            // Alias comes right after DELETE keyword
            if (sqlClient.dialect.isDeletedAliasRequired() && alias != null) {
                builder.sql(" ").sql(alias)
            }
            builder.sql(" from ").sql(tableName)
            if (alias != null) {
                addOperationHeadAlias(builder, depth)
            }
            return
        }

        builder.sql("update ")
        if (alias != null && sqlClient.dialect.isUpdateAliasRequired()) {
            builder.sql(alias)
        }
        if (disconnectingType == DisconnectingType.LOGICAL_DELETE &&
            sqlClient.dialect.isUpdateAliasRequired()
        ) {
            val logicalDeletedInfo = ctx.path.type.logicalDeletedInfo!!
            logicSetters(builder, logicalDeletedInfo, args)
        }

        if (alias != null && sqlClient.dialect.isUpdateAliasRequired()) {
            builder.sql(" from ")
        }
        builder.sql(tableName)

        if (alias != null) {
            addOperationHeadAlias(builder, depth)
        }

        if (disconnectingType == DisconnectingType.LOGICAL_DELETE &&
            !sqlClient.dialect.isUpdateAliasRequired()
        ) {
            val logicalDeletedInfo = ctx.path.type.logicalDeletedInfo!!
            logicSetters(builder, logicalDeletedInfo, args)
            return
        }

        builder.enter(AbstractSqlBuilder.ScopeType.SET)
        for (sourceGetter in sourceGetters) {
            builder.separator()
                .sql(sourceGetter)
                .sql(" = null")
        }
        builder.leave()
    }

    private fun <B : AbstractSqlBuilder<B>> addOperationHeadAlias(
        builder: B,
        depth: Int
    ) {
        if (sqlClient.dialect.isDeleteNeedsAsKeyword()) {
            builder.sql(" as ")
        } else {
            builder.sql(" ")
        }
        builder.sql(alias(depth) ?: "null")
    }

    fun addPredicates(
        builder: AbstractSqlBuilder<*>,
        args: DisconnectionArgs,
        depth: Int
    ) {
        if (builder is BatchSqlBuilder) {
            addPredicatesImpl(
                builder,
                args.deletedIds,
                args.caller,
                depth
            )
        } else {
            addPredicatesImpl(builder.assertSimple(), args, depth)
        }
        if (disconnectingType != DisconnectingType.PHYSICAL_DELETE) {
            val logicalDeletedInfo = ctx.path.type.logicalDeletedInfo
            if (logicalDeletedInfo != null) {
                builder.sql(" and ").logicalDeleteFilter(logicalDeletedInfo, alias(depth))
            }
        }
    }

    private fun addPredicatesImpl(
        builder: BatchSqlBuilder,
        deletedIds: Collection<Any?>?,
        caller: ChildTableOperator?,
        depth: Int
    ) {
        if (isJoinAllowed(deletedIds, caller)) {
            builder.sql("exists").enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            var deeper = parent!!
            var childDepth = depth + 1
            builder.sql("select * from ").sql(deeper.tableName).sql(" ").sql(alias(childDepth)!!)
            while (deeper.isJoinAllowed(deletedIds, caller)) {
                builder.sql(" inner join ").sql(deeper.parent!!.tableName).sql(" ").sql(alias(++childDepth)!!).sql(" on ")
                deeper.addJoinPredicates(builder, childDepth)
                deeper = deeper.parent!!
            }
            builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
            addJoinPredicates(builder, depth + 1)
            deeper.addPredicatesImpl(builder, deletedIds, caller, childDepth)
            builder.leave()
            builder.leave()
            return
        }

        builder.separator()

        if (deletedIds != null) {
            for (getter in if (this === caller) targetGetters else sourceGetters) {
                builder.separator()
                builder.sql(getter)
                    .sql(" = ")
                    .variable(getter)
            }
            return
        }
        ExclusiveIdPairPredicates.addPredicates(
            builder,
            sourceGetters,
            targetGetters
        )
    }

    private fun addPredicatesImpl(
        builder: SqlBuilder,
        args: DisconnectionArgs,
        depth: Int
    ) {
        if (isJoinAllowed(args.deletedIds, args.caller)) {
            builder.sql("exists").enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
            var deeper = parent!!
            var childDepth = depth + 1
            builder.sql("select * from ").sql(deeper.tableName).sql(" ").sql(alias(childDepth)!!)
            while (deeper.isJoinAllowed(args.deletedIds, args.caller)) {
                builder.sql(" inner join ").sql(deeper.parent!!.tableName).sql(" ").sql(alias(++childDepth)!!).sql(" on ")
                deeper.addJoinPredicates(builder, childDepth)
                deeper = deeper.parent!!
            }
            builder.enter(AbstractSqlBuilder.ScopeType.WHERE)
            addJoinPredicates(builder, depth + 1)
            deeper.addPredicatesImpl(builder, args, childDepth)
            builder.leave()
            builder.leave()
            return
        }

        builder.separator()

        val alias = alias(depth)
        val deletedIds = args.deletedIds
        if (deletedIds != null) {
            ComparisonPredicates.renderIn(
                false,
                ValueGetter.alias(
                    alias,
                    if (this === args.caller) targetGetters else sourceGetters
                ),
                deletedIds,
                builder
            )
            return
        }

        val retainedIdPairs = args.retainedIdPairs!!
        if (retainedIdPairs.entries().size == 1) {
            val tuple = retainedIdPairs.entries().iterator().next()
            ComparisonPredicates.renderCmp(
                "=",
                ValueGetter.alias(alias, sourceGetters),
                tuple._1,
                builder
            )
            if (tuple._2.isNotEmpty()) {
                builder.separator()
                ComparisonPredicates.renderIn(
                    true,
                    ValueGetter.alias(alias, targetGetters),
                    tuple._2,
                    builder
                )
            }
            return
        }
        ExclusiveIdPairPredicates.addPredicates(
            builder,
            ValueGetter.alias(alias, sourceGetters),
            ValueGetter.alias(alias, targetGetters),
            retainedIdPairs
        )
    }

    private fun isJoinAllowed(
        deletedIds: Collection<Any?>?,
        caller: ChildTableOperator?
    ): Boolean {
        if (parent == null || this === caller) {
            return false
        }
        if (deletedIds != null) {
            return parent !== caller
        }
        return true
    }

    private fun <B : AbstractSqlBuilder<B>> addJoinPredicates(
        builder: B,
        depth: Int
    ) {
        val sourceGetters = this.sourceGetters
        val parentGetters = ValueGetter.valueGetters(
            builder.sqlClient(),
            parent!!.ctx.path.type.idProp!!
        )
        val size = sourceGetters.size
        for (i in 0 until size) {
            val previousDepth = depth - 1
            val alias = alias(previousDepth) ?: "null"

            builder.separator()
                .sql(alias).sql(".")
                .sql(sourceGetters[i])
                .sql(" = ")
                .sql(alias(depth) ?: "null")
                .sql(".")
                .sql(parentGetters[i])
        }
    }

    private fun findDisconnectingIds(args: DisconnectionArgs, limit: Int): List<Any?> {
        val query = MutableRootQueryImpl<Table<*>>(
            sqlClient,
            ctx.path.type,
            ExecutionPurpose.command(queryReason),
            if (disconnectingType.isDelete() && !ctx.isLogicalDeleted()) {
                FilterLevel.IGNORE_ALL
            } else {
                FilterLevel.IGNORE_USER_FILTERS
            }
        )
        addDisconnectingConditions(query, query.getTable<Table<*>>(), args)
        var typedQuery: ConfigurableRootQuery<Table<*>, Any?> = query.select<Any?>(
            (query.tableLikeImplementor as TableImplementor<*>).getId<Any?>()
        )
        if (limit > 0) {
            typedQuery = typedQuery.limit(limit)
        }
        val ids: List<Any?> = typedQuery.execute(con)
        for (id in ids) {
            ctx.addDisconnectedId(id)
        }
        return ids
    }

    @Suppress("UNCHECKED_CAST")
    private fun findDisconnectingObjects(args: DisconnectionArgs): List<ImmutableSpi> {
        val query = MutableRootQueryImpl<Table<*>>(
            sqlClient,
            ctx.path.type,
            ExecutionPurpose.command(queryReason),
            if (disconnectingType.isDelete() && !ctx.isLogicalDeleted()) {
                FilterLevel.IGNORE_ALL
            } else {
                FilterLevel.IGNORE_USER_FILTERS
            }
        )
        addDisconnectingConditions(query, query.getTable<Table<*>>(), args)
        val rows: List<ImmutableSpi> = query.select<ImmutableSpi>(
            query.getTable<Table<*>>() as Selection<ImmutableSpi>
        ).execute(con)
        val idPropId: PropId = ctx.path.type.idProp!!.id
        for (row in rows) {
            val id = row.__get(idPropId)
            ctx.addDisconnectedId(id)
        }
        return rows
    }

    private fun addDisconnectingConditions(
        query: AbstractMutableQueryImpl,
        table: Table<*>,
        args: DisconnectionArgs
    ) {
        val p = parent
        if (this !== args.caller && p != null) {
            val parentTable = table.join<Table<*>>(ctx.backProp!!)
            p.addDisconnectingConditions(query, parentTable, args)
            return
        }

        val deletedIds = args.deletedIds
        if (deletedIds != null) {
            if (deletedIds.isNotEmpty()) {
                if (this === args.caller) {
                    query.where(table.getId<Any?>().`in`(deletedIds))
                } else {
                    query.where(table.getAssociatedId<Any?>(ctx.backProp!!).`in`(deletedIds))
                }
            }
            return
        }
        val retainedIdPairs = args.retainedIdPairs!!
        if (retainedIdPairs.entries().size == 1) {
            query.where(
                table.getAssociatedId<Any?>(ctx.backProp!!).`in`(
                    Tuple2.projection1<Any?>(retainedIdPairs.entries())
                )
            )
            if (retainedIdPairs.tuples().isNotEmpty()) {
                query.where(
                    table.getId<Any?>().notIn(
                        Tuple2.projection2<Any?>(retainedIdPairs.tuples())
                    )
                )
            }
            return
        }
        query.where(
            table.getAssociatedId<Any?>(ctx.backProp!!).`in`(
                Tuple2.projection1<Any?>(retainedIdPairs.entries())
            )
        )
        if (retainedIdPairs.tuples().isNotEmpty()) {
            query.where(
                Expression.tuple(
                    table.getAssociatedId<Any?>(ctx.backProp!!),
                    table.getId<Any?>()
                ).notIn(retainedIdPairs.tuples())
            )
        }
    }

    private fun subOperators(): List<ChildTableOperator> =
        AbstractAssociationOperator.createSubOperators(
            ctx.options.sqlClient,
            ctx.path,
            disconnectingType,
            Function { backProp -> ChildTableOperator(this, backProp) }
        )

    private fun middleTableOperators(): List<MiddleTableOperator> =
        AbstractAssociationOperator.createMiddleTableOperators(
            ctx.options.sqlClient,
            ctx.path,
            disconnectingType,
            Function { prop -> MiddleTableOperator.propOf(this, prop) },
            Function { backProp -> MiddleTableOperator.backPropOf(this, backProp) }
        )

    private fun currentDepth(args: DisconnectionArgs): Int =
        if (isJoinAllowed(args.deletedIds, args.caller)) 1 else 0

    override fun toString(): String = "ChildTableOperator(${ctx.path})"

    private companion object {

        fun alias(depth: Int): String? =
            if (depth == 0) {
                null
            } else {
                "tb_${depth}_"
            }
    }
}
